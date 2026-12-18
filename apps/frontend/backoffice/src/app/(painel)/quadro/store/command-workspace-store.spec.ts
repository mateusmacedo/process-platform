import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { createFakeBoardService } from './board-service-test-kit';
import { createCommandWorkspaceStore } from './command-workspace-store';

function setup() {
  const service = createFakeBoardService();
  let keys = 0;
  const store = createCommandWorkspaceStore({
    api: service,
    workspaceId: 'w-1',
    newKey: () => {
      keys += 1;
      return `key-auto-${keys}`;
    },
  });
  return { service, store };
}

describe('createCommandWorkspaceStore', () => {
  it('lê a lista vazia do workspace sem criar quadro nenhum', async () => {
    const { service, store } = setup();

    const result = await store.loadList();

    expect(result).toEqual({ kind: 'found', boards: [] });
    expect(service.calls.map((call) => call.method)).toEqual(['listBoards']);
  });

  it('lê todas as páginas da lista', async () => {
    const { service, store } = setup();
    service.seed({ id: 'b-1', name: 'Compras' });
    service.seed({ id: 'b-2', name: 'Vendas' });
    service.setPageSize(1);

    const result = await store.loadList();

    expect(result).toEqual({
      kind: 'found',
      boards: [
        { id: 'b-1', name: 'Compras' },
        { id: 'b-2', name: 'Vendas' },
      ],
    });
    expect(service.calls.map((call) => call.method)).toEqual([
      'listBoards',
      'listBoards',
    ]);
  });

  it('devolve a falha da leitura da lista com o texto do code', async () => {
    const { service, store } = setup();
    service.failNext({
      method: 'listBoards',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });

    const result = await store.loadList();

    expect(result).toEqual({
      kind: 'failed',
      message: BOARD_ERROR_MESSAGES.board_unavailable,
    });
  });

  it('cria o quadro com o prefixo e devolve o id que o serviço deu', async () => {
    const { service, store } = setup();

    const outcome = await store.create({
      name: 'Vendas',
      codePrefix: 'VD',
      idempotencyKey: 'key-create',
    });

    expect(outcome).toEqual({
      kind: 'created',
      board: { id: expect.any(String), name: 'Vendas' },
    });
    expect(service.calls.at(-1)).toMatchObject({
      method: 'createBoard',
      idempotencyKey: 'key-create',
    });
  });

  it('recusa a criação com o texto do code', async () => {
    const { service, store } = setup();
    service.failNext({
      method: 'createBoard',
      failure: {
        kind: 'unexpected',
        status: 403,
        code: 'forbidden',
      },
    });

    const outcome = await store.create({ name: 'Vendas', codePrefix: 'VD' });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.forbidden,
    });
  });

  it('renomeia com a revisão lida na lista e gera a chave quando a tela não manda', async () => {
    const { service, store } = setup();
    service.seed({ id: 'b-1', name: 'Compras' });
    await store.loadList();

    const refusal = await store.rename({ boardId: 'b-1', name: 'Suprimentos' });

    expect(refusal).toBeNull();
    expect(service.calls.at(-1)).toEqual({
      method: 'changeBoard',
      idempotencyKey: 'key-auto-1',
      revision: 1,
    });
  });

  it('no 412 da renomeação, relê o quadro e a nova tentativa sai com a revisão dele', async () => {
    const { service, store } = setup();
    service.seed({ id: 'b-1', name: 'Compras' });
    await store.loadList();
    await service.board.chooseRule({
      workspaceId: 'w-1',
      boardId: 'b-1',
      rule: 'parentWaitsChildren',
      enabled: true,
      idempotencyKey: 'outra-aba',
    });

    const first = await store.rename({ boardId: 'b-1', name: 'X' });
    const second = await store.rename({ boardId: 'b-1', name: 'X' });

    expect(first).toBe(BOARD_ERROR_MESSAGES.precondition_failed);
    expect(second).toBeNull();
    expect(service.calls.at(-1)).toMatchObject({
      method: 'changeBoard',
      revision: 2,
    });
  });

  it('exclui o quadro sem cards e recusa o quadro com cards', async () => {
    const { service, store } = setup();
    service.seed({ id: 'b-1', name: 'Vazio' });
    service.seed({
      id: 'b-2',
      name: 'Cheio',
      columns: [{ id: 'c', name: 'C', cards: [{ id: 'k', title: 'K' }] }],
    });
    await store.loadList();
    const opened = store.board('b-1');

    const removed = await store.remove({ boardId: 'b-1' });
    const refused = await store.remove({ boardId: 'b-2' });

    expect(removed).toBeNull();
    expect(refused).toBe(BOARD_ERROR_MESSAGES.board_has_cards);
    expect(store.board('b-1')).not.toBe(opened);
  });

  it('devolve sempre o mesmo quadro para o mesmo id', () => {
    const { store } = setup();

    expect(store.board('b-1')).toBe(store.board('b-1'));
  });
});
