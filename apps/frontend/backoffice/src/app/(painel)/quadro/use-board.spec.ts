import { act, renderHook } from '@testing-library/react';

import { createFakeBoardService } from './store/board-service-test-kit';
import type { BoardCommandStore } from './store/board-store';
import { createCommandBoardStore } from './store/command-board-store';
import { useBoard } from './use-board';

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

async function settle(): Promise<void> {
  for (let round = 0; round < 5; round += 1) {
    await act(() => Promise.resolve());
  }
}

describe('useBoard', () => {
  it('mostra o carregando até a primeira leitura e depois o quadro do serviço', async () => {
    const store = storeWith();
    const { result } = renderHook(() => useBoard({ store }));
    expect(result.current.storage.phase).toEqual({ kind: 'loading' });
    expect(result.current.board.lanes).toEqual([]);

    await settle();

    expect(result.current.loaded).toBe(true);
    expect(result.current.board.lanes[0]?.cards.map((card) => card.id)).toEqual(
      ['x', 'y'],
    );
  });

  it('descarta a leitura que chega depois de a tela sair', async () => {
    const store = storeWith();
    const { result, unmount } = renderHook(() => useBoard({ store }));
    unmount();
    await settle();

    expect(result.current.loaded).toBe(false);
  });

  it('recomeça a leitura quando o quadro troca', async () => {
    const first = storeWith();
    const { result, rerender } = renderHook(
      ({ store }) => useBoard({ store }),
      { initialProps: { store: first } },
    );
    await settle();
    expect(result.current.loaded).toBe(true);

    const second = storeWith();
    rerender({ store: second });

    expect(result.current.storage.phase).toEqual({ kind: 'loading' });
    await settle();
    expect(result.current.loaded).toBe(true);
  });

  it('lê a página seguinte da coluna e termina o envio com a situação da gravação', async () => {
    const service = createFakeBoardService();
    service.pageSize = 1;
    const store = storeWith(service);
    const { result } = renderHook(() => useBoard({ store }));
    await settle();
    expect(result.current.board.lanes[0]?.cards).toHaveLength(1);

    act(() => result.current.loadMore?.('c-1'));
    await settle();

    expect(result.current.board.lanes[0]?.cards).toHaveLength(2);
    await expect(result.current.storage.flush?.()).resolves.toEqual({
      kind: 'saved',
    });
  });

  it('esconde a coluna de arquivados só na tela, sem chamar o serviço', async () => {
    const service = createFakeBoardService();
    const store = storeWith(service);
    const { result } = renderHook(() => useBoard({ store }));
    await settle();
    const callsBefore = service.calls.length;

    act(() => result.current.commands.setArchiveLaneHidden(true));

    expect(result.current.board.config.archiveLaneHidden).toBe(true);
    expect(service.calls).toHaveLength(callsBefore);
  });
});
