import { act, renderHook, waitFor } from '@testing-library/react';
import { createElement, type ReactNode } from 'react';

import {
  SwitchGuardProvider,
  type SwitchGuardRegistry,
  useSwitchGuards,
} from '@/core/session/switch-guards';

import { createFakeBoardService } from './store/board-service-test-kit';
import type { BoardCommandStore } from './store/board-store';
import { createCommandBoardStore } from './store/command-board-store';
import { useBoard } from './use-board';
import { boardRead } from './use-board-test-kit';

function storeWith(service = createFakeBoardService()): BoardCommandStore {
  service.seed({
    id: 'b-1',
    name: 'Vendas',
    columns: [
      {
        id: 'c-1',
        name: 'A fazer',
        cards: [
          { id: 'x', title: 'Contrato' },
          { id: 'y', title: 'Proposta' },
        ],
      },
    ],
  });
  return createCommandBoardStore({
    api: service,
    workspaceId: 'w-1',
    boardId: 'b-1',
  });
}

let registry: SwitchGuardRegistry | null = null;

function Probe() {
  registry = useSwitchGuards();
  return null;
}

describe('useBoard', () => {
  it('mostra o carregando até a primeira leitura e depois o quadro do serviço', async () => {
    const store = storeWith();
    const { result } = renderHook(() => useBoard({ store }));
    expect(result.current.storage.phase).toEqual({ kind: 'loading' });
    expect(result.current.board.lanes).toEqual([]);

    await boardRead(result);

    expect(result.current.loaded).toBe(true);
    expect(result.current.board.lanes[0]?.cards.map((card) => card.id)).toEqual(
      ['x', 'y'],
    );
  });

  it('descarta a leitura que chega depois de a tela sair', async () => {
    const store = storeWith();
    const { result, unmount } = renderHook(() => useBoard({ store }));
    unmount();
    await waitFor(() => expect(store.snapshot().board).not.toBeNull());

    expect(result.current.loaded).toBe(false);
  });

  it('recomeça a leitura quando o quadro troca', async () => {
    const first = storeWith();
    const { result, rerender } = renderHook(
      ({ store }) => useBoard({ store }),
      { initialProps: { store: first } },
    );
    await boardRead(result);
    expect(result.current.loaded).toBe(true);

    const second = storeWith();
    rerender({ store: second });

    expect(result.current.storage.phase).toEqual({ kind: 'loading' });
    await boardRead(result);
    expect(result.current.loaded).toBe(true);
  });

  it('lê a página seguinte da coluna e termina o envio com a situação da gravação', async () => {
    const service = createFakeBoardService();
    service.setPageSize(1);
    const store = storeWith(service);
    const { result } = renderHook(() => useBoard({ store }));
    await boardRead(result);
    expect(result.current.board.lanes[0]?.cards).toHaveLength(1);

    act(() => result.current.loadMore?.('c-1'));

    await waitFor(() =>
      expect(result.current.board.lanes[0]?.cards).toHaveLength(2),
    );
    await expect(result.current.storage.flush?.()).resolves.toEqual({
      kind: 'saved',
    });
  });

  it('esconde a coluna de arquivados só na tela, sem chamar o serviço', async () => {
    const service = createFakeBoardService();
    const store = storeWith(service);
    const { result } = renderHook(() => useBoard({ store }));
    await boardRead(result);
    const callsBefore = service.calls.length;

    act(() => result.current.commands.setArchiveLaneHidden(true));

    expect(result.current.board.config.archiveLaneHidden).toBe(true);
    expect(service.calls).toHaveLength(callsBefore);
  });
});

describe('useBoard na troca de espaço', () => {
  function wrapper({ children }: Readonly<{ children: ReactNode }>) {
    return createElement(
      SwitchGuardProvider,
      null,
      createElement(Probe),
      children,
    );
  }

  it('só segura a troca enquanto há gravação pendente, sem oferecer salvar', async () => {
    const store = storeWith();
    const { result } = renderHook(() => useBoard({ store }), { wrapper });
    await boardRead(result);
    expect(registry?.pending()).toEqual([]);

    act(() =>
      result.current.commands.renameLane({ laneId: 'c-1', title: 'Novo' }),
    );

    expect(registry?.pending()).toEqual([
      { hasChanges: true, discard: expect.any(Function) },
    ]);
    await act(async () => {
      await result.current.storage.flush?.();
    });
    expect(registry?.pending()).toEqual([]);
  });
});
