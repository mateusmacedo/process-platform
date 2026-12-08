import { act, renderHook, waitFor } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { boardStorageKey } from './model/workspace';
import { createFakeBoardService } from './store/board-service-test-kit';
import { createCommandWorkspaceStore } from './store/command-workspace-store';
import { boardViewKey } from './use-board-view';
import { collapsedLanesKey } from './use-collapsed-lanes';
import { useServiceWorkspace } from './use-service-workspace';
import { opened, withTwoBoards } from './use-service-workspace-test-kit';

describe('useServiceWorkspace: excluir, escolher e reler', () => {
  afterEach(() => localStorage.clear());

  it('exclui o quadro aberto, passa para o vizinho e apaga as preferências de tela dele', async () => {
    const { service, result } = await opened();
    const key = boardStorageKey('b-1');
    localStorage.setItem(collapsedLanesKey(key), '["l-1"]');
    localStorage.setItem(boardViewKey(key), '{"view":"list"}');

    await act(async () => {
      result.current.commands.remove('b-1');
    });

    expect(result.current.boards).toEqual([{ id: 'b-2', name: 'Compras' }]);
    expect(result.current.activeId).toBe('b-2');
    expect(localStorage.getItem(collapsedLanesKey(key))).toBeNull();
    expect(localStorage.getItem(boardViewKey(key))).toBeNull();
    expect(service.calls.map((call) => call.method)).toContain('removeBoard');
  });

  it('exclui o último quadro e fica sem quadro aberto', async () => {
    const { result } = await opened({
      seed: (service) => service.seed({ id: 'b-1', name: 'Vendas' }),
    });

    await act(async () => {
      result.current.commands.remove('b-1');
    });

    expect(result.current.boards).toEqual([]);
    expect(result.current.activeId).toBe('');
  });

  it('devolve o quadro ao lugar dele, com o aviso, quando o serviço não exclui', async () => {
    const { service, result } = await opened();
    service.failNext({
      method: 'removeBoard',
      failure: {
        kind: 'server',
        status: 403,
        code: 'forbidden',
      },
    });

    act(() => {
      result.current.commands.remove('b-1');
    });

    await waitFor(() =>
      expect(result.current.failure).toBe(
        `Não foi possível excluir o quadro Vendas. ${BOARD_ERROR_MESSAGES.forbidden}`,
      ),
    );
    expect(result.current.boards.map((board) => board.id)).toEqual([
      'b-1',
      'b-2',
    ]);
  });

  it('não faz nada ao excluir quadro que não existe', async () => {
    const { service, result } = await opened();
    const callsBefore = service.calls.length;

    act(() => result.current.commands.remove('sumiu'));

    expect(service.calls).toHaveLength(callsBefore);
  });

  it('escolhe só quadro que está na lista', async () => {
    const { result } = await opened();

    act(() => result.current.commands.select('b-2'));
    expect(result.current.activeId).toBe('b-2');

    act(() => result.current.commands.select('sumiu'));
    expect(result.current.activeId).toBe('b-2');
  });

  it('relê a lista na volta para a aba e passa para o primeiro quando o aberto saiu', async () => {
    const { service, store, result } = await opened({ requested: 'b-2' });
    await expect(store.remove({ boardId: 'b-2' })).resolves.toBeNull();
    expect(service.calls.map((call) => call.method)).toContain('removeBoard');

    act(() => {
      window.dispatchEvent(new Event('blur'));
      window.dispatchEvent(new Event('focus'));
    });

    await waitFor(() =>
      expect(result.current.boards).toEqual([{ id: 'b-1', name: 'Vendas' }]),
    );
    expect(result.current.activeId).toBe('b-1');
  });

  it('ignora a lista que chega depois de a tela sair', async () => {
    const service = createFakeBoardService();
    withTwoBoards(service);
    const store = createCommandWorkspaceStore({
      api: service,
      workspaceId: 'w-1',
    });
    const loadList = vi.spyOn(store, 'loadList');
    const { result, unmount } = renderHook(() =>
      useServiceWorkspace({ store, readRequestedId: () => null }),
    );
    unmount();
    await act(async () => {
      await loadList.mock.results[0]?.value;
    });

    expect(loadList).toHaveBeenCalledTimes(1);
    expect(result.current.loaded).toBe(false);
  });
});
