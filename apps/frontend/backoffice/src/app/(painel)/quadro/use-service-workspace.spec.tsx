import { act, renderHook } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { createFakeBoardService } from './store/board-service-test-kit';
import { createCommandWorkspaceStore } from './store/command-workspace-store';
import { useServiceWorkspace } from './use-service-workspace';
import {
  listRead,
  opened,
  setupWorkspace,
} from './use-service-workspace-test-kit';

describe('useServiceWorkspace: leitura da lista', () => {
  afterEach(() => localStorage.clear());

  it('espera a lista do serviço e abre o primeiro quadro', async () => {
    const { result } = setupWorkspace();
    expect(result.current.phase).toEqual({ kind: 'loading' });
    expect(result.current.loaded).toBe(false);

    await listRead(result);

    expect(result.current.loaded).toBe(true);
    expect(result.current.boards).toEqual([
      { id: 'b-1', name: 'Vendas' },
      { id: 'b-2', name: 'Compras' },
    ]);
    expect(result.current.activeId).toBe('b-1');
  });

  it('abre o quadro pedido no endereço quando ele está na lista', async () => {
    const { result } = await opened({ requested: 'b-2' });

    expect(result.current.activeId).toBe('b-2');
  });

  it('fica sem quadro aberto quando o espaço não tem quadro nenhum', async () => {
    const { result } = await opened({ seed: () => undefined });

    expect(result.current.boards).toEqual([]);
    expect(result.current.activeId).toBe('');
  });

  it('mostra a falha da leitura com o texto do code e lê de novo quando pedem', async () => {
    const service = createFakeBoardService();
    service.failNext({
      method: 'listBoards',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    const store = createCommandWorkspaceStore({
      api: service,
      workspaceId: 'w-1',
    });
    const { result } = renderHook(() =>
      useServiceWorkspace({ store, readRequestedId: () => null }),
    );
    await listRead(result);

    expect(result.current.phase).toEqual({
      kind: 'failed',
      message: BOARD_ERROR_MESSAGES.board_unavailable,
    });

    act(() => result.current.retryLoad());
    expect(result.current.phase).toEqual({ kind: 'loading' });
    await listRead(result);

    expect(result.current.loaded).toBe(true);
  });
});
