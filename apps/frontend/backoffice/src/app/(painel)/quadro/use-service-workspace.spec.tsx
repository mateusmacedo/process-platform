import { act, renderHook } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { boardStorageKey } from './model/workspace';
import {
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';
import { createCommandWorkspaceStore } from './store/command-workspace-store';
import { boardViewKey } from './use-board-view';
import { collapsedLanesKey } from './use-collapsed-lanes';
import { useServiceWorkspace } from './use-service-workspace';

interface SetupParams {
  readonly requested?: string | null;
  readonly seed?: (service: FakeBoardService) => void;
}

function withTwoBoards(service: FakeBoardService): void {
  service.seed({ id: 'b-1', name: 'Vendas' });
  service.seed({ id: 'b-2', name: 'Compras' });
}

function setup(params: SetupParams = {}) {
  const service = createFakeBoardService();
  (params.seed ?? withTwoBoards)(service);
  const store = createCommandWorkspaceStore({
    api: service,
    workspaceId: 'w-1',
  });
  const hook = renderHook(() =>
    useServiceWorkspace({
      store,
      readRequestedId: () => params.requested ?? null,
    }),
  );
  return { service, store, ...hook };
}

/** Deixa o React aplicar o que as respostas do serviço simulado mudaram. */
async function settle(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

async function opened(params: SetupParams = {}) {
  const view = setup(params);
  await settle();
  return view;
}

describe('useServiceWorkspace', () => {
  afterEach(() => localStorage.clear());

  it('espera a lista do serviço e abre o primeiro quadro', async () => {
    const { result } = setup();
    expect(result.current.phase).toEqual({ kind: 'loading' });
    expect(result.current.loaded).toBe(false);

    await settle();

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
    service.failNext('listBoards', {
      kind: 'server',
      status: 502,
      code: 'board_unavailable',
    });
    const store = createCommandWorkspaceStore({
      api: service,
      workspaceId: 'w-1',
    });
    const { result } = renderHook(() =>
      useServiceWorkspace({ store, readRequestedId: () => null }),
    );
    await settle();

    expect(result.current.phase).toEqual({
      kind: 'failed',
      message: BOARD_ERROR_MESSAGES.board_unavailable,
    });

    act(() => result.current.retryLoad());
    expect(result.current.phase).toEqual({ kind: 'loading' });
    await settle();

    expect(result.current.loaded).toBe(true);
  });

  it('cria o quadro com o id do serviço e o abre', async () => {
    const { result } = await opened();
    let id: string | undefined;

    await act(async () => {
      id = await result.current.commands.create({
        name: ' Estoque ',
        keyPrefix: 'ES',
      });
    });

    expect(id).toBeDefined();
    expect(result.current.activeId).toBe(id);
    expect(result.current.boards.at(-1)).toEqual({ id, name: 'Estoque' });
  });

  it('não chama o serviço com nome vazio', async () => {
    const { service, result } = await opened();
    const callsBefore = service.calls.length;
    let id: string | undefined = 'não chamou';

    await act(async () => {
      id = await result.current.commands.create({
        name: '  ',
        keyPrefix: 'QD',
      });
    });

    expect(id).toBeUndefined();
    expect(service.calls).toHaveLength(callsBefore);
  });

  it('mostra a recusa da criação, com o texto do code', async () => {
    const { service, result } = await opened();
    service.failNext('createBoard', {
      kind: 'server',
      status: 403,
      code: 'forbidden',
    });
    let id: string | undefined = 'não chamou';

    await act(async () => {
      id = await result.current.commands.create({
        name: 'Estoque',
        keyPrefix: 'ES',
      });
    });

    expect(id).toBeUndefined();
    expect(result.current.failure).toBe(
      `Não foi possível criar o quadro Estoque. ${BOARD_ERROR_MESSAGES.forbidden}`,
    );
    act(() => result.current.dismissFailure());
    expect(result.current.failure).toBeNull();
  });

  it('renomeia o quadro na lista e no serviço', async () => {
    const { service, result } = await opened();

    await act(async () => {
      result.current.commands.rename({ boardId: 'b-1', name: ' Vendas 2026 ' });
    });

    expect(result.current.boards[0]).toEqual({
      id: 'b-1',
      name: 'Vendas 2026',
    });
    expect(service.calls.map((call) => call.method)).toContain('changeBoard');
  });

  it('não renomeia para o mesmo nome, para nome vazio nem quadro que não existe', async () => {
    const { service, result } = await opened();
    const callsBefore = service.calls.length;

    act(() => {
      result.current.commands.rename({ boardId: 'b-1', name: 'Vendas' });
      result.current.commands.rename({ boardId: 'b-1', name: '  ' });
      result.current.commands.rename({ boardId: 'sumiu', name: 'Outro' });
    });

    expect(service.calls).toHaveLength(callsBefore);
  });

  it('volta o nome antigo, com o aviso, quando o serviço recusa renomear', async () => {
    const { service, result } = await opened();
    service.failNext('changeBoard', {
      kind: 'server',
      status: 403,
      code: 'forbidden',
    });

    await act(async () => {
      result.current.commands.rename({ boardId: 'b-1', name: 'Outro' });
    });
    await settle();

    expect(result.current.boards[0]).toEqual({ id: 'b-1', name: 'Vendas' });
    expect(result.current.failure).toBe(
      `Não foi possível renomear o quadro Vendas. ${BOARD_ERROR_MESSAGES.forbidden}`,
    );
  });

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
    service.failNext('removeBoard', {
      kind: 'server',
      status: 403,
      code: 'forbidden',
    });

    await act(async () => {
      result.current.commands.remove('b-1');
    });
    await settle();

    expect(result.current.boards.map((board) => board.id)).toEqual([
      'b-1',
      'b-2',
    ]);
    expect(result.current.failure).toBe(
      `Não foi possível excluir o quadro Vendas. ${BOARD_ERROR_MESSAGES.forbidden}`,
    );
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

    await act(async () => {
      window.dispatchEvent(new Event('blur'));
      window.dispatchEvent(new Event('focus'));
      await Promise.resolve();
    });
    await settle();

    expect(result.current.boards).toEqual([{ id: 'b-1', name: 'Vendas' }]);
    expect(result.current.activeId).toBe('b-1');
  });

  it('ignora a lista que chega depois de a tela sair', async () => {
    const { result, unmount } = setup();
    unmount();
    await settle();

    expect(result.current.loaded).toBe(false);
  });
});
