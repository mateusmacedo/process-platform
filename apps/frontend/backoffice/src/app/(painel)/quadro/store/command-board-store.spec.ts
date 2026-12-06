import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import type { Board } from '../model/board';
import {
  type BoardSeed,
  createFakeBoardService,
  type FakeBoardService,
} from './board-service-test-kit';
import { createCommandBoardStore } from './command-board-store';

const SEED: BoardSeed = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  columns: [
    {
      id: 'todo',
      name: 'A fazer',
      cards: [
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta' },
      ],
    },
    {
      id: 'doing',
      name: 'Em andamento',
      wip: { limit: 1, strict: true },
      cards: [{ id: 'k-d', title: 'Cadeira' }],
    },
    { id: 'done', name: 'Concluído' },
  ],
};

function setup(seed: BoardSeed = SEED) {
  const service = createFakeBoardService();
  service.seed(seed);
  let keys = 0;
  const store = createCommandBoardStore({
    api: service,
    workspaceId: 'w-1',
    boardId: seed.id,
    newKey: () => {
      keys += 1;
      return `key-${keys}`;
    },
  });
  return { service, store };
}

function laneOf(board: Board | null, laneId: string) {
  return board?.lanes.find((lane) => lane.id === laneId);
}

function titlesIn(board: Board | null, laneId: string): string[] {
  return laneOf(board, laneId)?.cards.map((card) => card.title) ?? [];
}

function methods(service: FakeBoardService): string[] {
  return service.calls.map((call) => call.method);
}

describe('createCommandBoardStore: leitura', () => {
  it('lê o quadro e a primeira página de cada coluna', async () => {
    const { store } = setup();

    const result = await store.load();

    expect(result.kind).toBe('found');
    const board = store.snapshot().board;
    expect(board?.lanes.map((lane) => lane.title)).toEqual([
      'A fazer',
      'Em andamento',
      'Concluído',
    ]);
    expect(titlesIn(board, 'todo')).toEqual(['Papel', 'Toner', 'Caneta']);
    expect(laneOf(board, 'doing')).toMatchObject({
      wipLimit: 1,
      wipStrict: true,
      cardCount: 1,
      page: { kind: 'ready', hasMore: false },
    });
    expect(board?.config.keyPrefix).toBe('CP');
    expect(store.snapshot().status).toEqual({ kind: 'saved' });
  });

  it('devolve a falha da leitura do quadro com o texto do code', async () => {
    const { service, store } = setup();
    service.failNext('viewBoard', {
      kind: 'unexpected',
      status: 403,
      code: 'forbidden',
    });

    const result = await store.load();

    expect(result).toEqual({
      kind: 'failed',
      message: BOARD_ERROR_MESSAGES.forbidden,
    });
  });

  it('lê os cards em páginas e busca a seguinte só quando pedem', async () => {
    const { service, store } = setup();
    service.pageSize = 2;
    await store.load();

    const first = laneOf(store.snapshot().board, 'todo');
    await store.loadMore('todo');
    const second = laneOf(store.snapshot().board, 'todo');
    await store.loadMore('todo');

    expect(first?.cards).toHaveLength(2);
    expect(first?.page).toEqual({ kind: 'ready', hasMore: true });
    expect(first?.cardCount).toBe(3);
    expect(second?.cards.map((card) => card.title)).toEqual([
      'Papel',
      'Toner',
      'Caneta',
    ]);
    expect(second?.page).toEqual({ kind: 'ready', hasMore: false });
    expect(
      methods(service).filter((name) => name === 'listCards'),
    ).toHaveLength(4);
  });

  it('mostra a falha da coluna na leitura dela e lê de novo quando pedem', async () => {
    const { service, store } = setup();
    service.failNext('listCards', { kind: 'network' });
    await store.load();
    const failedLane = laneOf(store.snapshot().board, 'todo');

    await store.loadMore('todo');

    expect(failedLane?.page).toEqual({
      kind: 'failed',
      message: expect.stringContaining('servidor'),
    });
    expect(titlesIn(store.snapshot().board, 'todo')).toHaveLength(3);
    expect(laneOf(store.snapshot().board, 'todo')?.page?.kind).toBe('ready');
  });

  it('ignora o pedido de mais cards da coluna que não existe', async () => {
    const { service, store } = setup();
    await store.load();
    const before = service.calls.length;

    await store.loadMore('nenhuma');

    expect(service.calls).toHaveLength(before);
  });
});

describe('createCommandBoardStore: movimento', () => {
  it('mostra o movimento na hora e confirma com o card que o serviço devolve', async () => {
    const { service, store } = setup();
    await store.load();

    const sent = store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });
    const preview = store.snapshot();
    const outcome = await sent;

    expect(titlesIn(preview.board, 'done')).toEqual(['Papel']);
    expect(preview.status).toEqual({ kind: 'pending' });
    expect(outcome).toEqual({ kind: 'done', createdId: undefined });
    const board = store.snapshot().board;
    expect(titlesIn(board, 'todo')).toEqual(['Toner', 'Caneta']);
    expect(laneOf(board, 'todo')?.cardCount).toBe(2);
    expect(laneOf(board, 'done')?.cardCount).toBe(1);
    expect(service.calls.at(-1)).toEqual({
      method: 'moveCard',
      idempotencyKey: 'key-1',
      revision: undefined,
    });
  });

  it('reordena na mesma coluna, antes do card pedido', async () => {
    const { store } = setup();
    await store.load();

    await store.send({
      kind: 'move-card',
      cardId: 'k-c',
      columnId: 'todo',
      beforeCardId: 'k-a',
    });

    expect(titlesIn(store.snapshot().board, 'todo')).toEqual([
      'Caneta',
      'Papel',
      'Toner',
    ]);
    expect(laneOf(store.snapshot().board, 'todo')?.cardCount).toBe(3);
  });

  it('no limite rígido, diz a ocupação e onde o card continua, e o devolve à origem', async () => {
    const { store } = setup();
    await store.load();

    const outcome = await store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'doing',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message:
        'Em andamento está com 1 de 1 cartão. Seu cartão continua em A fazer.',
    });
    expect(titlesIn(store.snapshot().board, 'todo')).toContain('Papel');
    expect(titlesIn(store.snapshot().board, 'doing')).toEqual(['Cadeira']);
  });

  it('sem conseguir reler as colunas, usa o texto do code no limite', async () => {
    const { service, store } = setup();
    await store.load();
    service.failNext('moveCard', {
      kind: 'unexpected',
      status: 409,
      code: 'column_wip_limit',
    });
    service.failNext('viewBoard', { kind: 'network' });

    const outcome = await store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_wip_limit,
    });
  });

  it('recusa com o texto do code o movimento para a coluna travada', async () => {
    const { store } = setup({
      id: 'b-2',
      name: 'Travado',
      columns: [
        { id: 'a', name: 'A', cards: [{ id: 'k-1', title: 'Um' }] },
        { id: 'b', name: 'B', locked: true },
      ],
    });
    await store.load();

    const outcome = await store.send({
      kind: 'move-card',
      cardId: 'k-1',
      columnId: 'b',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_locked,
    });
  });

  it('para na falha passageira e repete a mesma chave na nova tentativa', async () => {
    const { service, store } = setup();
    await store.load();
    service.failNext('moveCard', { kind: 'network' });

    const sent = store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });
    await store.flush();
    const stalled = store.snapshot();
    store.retry();
    const outcome = await sent;

    expect(stalled.status).toMatchObject({ kind: 'failed', busy: false });
    expect(titlesIn(stalled.board, 'done')).toEqual(['Papel']);
    expect(outcome.kind).toBe('done');
    const moves = service.calls.filter((call) => call.method === 'moveCard');
    expect(moves.map((call) => call.idempotencyKey)).toEqual([
      'key-1',
      'key-1',
    ]);
    expect(store.snapshot().status).toEqual({ kind: 'saved' });
  });

  it('envia as intenções uma de cada vez, na ordem pedida', async () => {
    const { service, store } = setup();
    await store.load();

    const first = store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });
    const second = store.send({
      kind: 'move-card',
      cardId: 'k-b',
      columnId: 'done',
    });
    await Promise.all([first, second]);

    expect(titlesIn(store.snapshot().board, 'done')).toEqual([
      'Papel',
      'Toner',
    ]);
    expect(
      service.calls
        .filter((call) => call.method === 'moveCard')
        .map((call) => call.idempotencyKey),
    ).toEqual(['key-1', 'key-2']);
  });
});

describe('createCommandBoardStore: cards e colunas', () => {
  it('cria o card no fim da coluna e devolve o id que o serviço deu', async () => {
    const { store } = setup();
    await store.load();

    const outcome = await store.send({
      kind: 'add-card',
      columnId: 'done',
      title: 'Mesa',
    });

    expect(outcome.kind).toBe('done');
    const created = outcome.kind === 'done' ? outcome.createdId : undefined;
    const lane = laneOf(store.snapshot().board, 'done');
    expect(lane?.cards.map((card) => card.id)).toEqual([created]);
    expect(lane?.cardCount).toBe(1);
  });

  it('edita o card com a revisão lida em If-Match', async () => {
    const { service, store } = setup();
    await store.load();

    await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'Papel A4',
      description: 'Resma',
    });

    expect(titlesIn(store.snapshot().board, 'todo')[0]).toBe('Papel A4');
    expect(service.calls.at(-1)).toMatchObject({
      method: 'editCard',
      revision: 1,
    });
  });

  it('no 412 da edição, relê o card e pede para refazer', async () => {
    const { service, store } = setup();
    await store.load();
    service.editElsewhere('k-a', 'Papel reciclado');

    const outcome = await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'Papel A4',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.precondition_failed,
    });
    expect(titlesIn(store.snapshot().board, 'todo')[0]).toBe('Papel reciclado');
    expect(methods(service).at(-1)).toBe('viewCard');
  });

  it('acrescenta a coluna no fim, já lida', async () => {
    const { store } = setup();
    await store.load();

    const outcome = await store.send({ kind: 'add-column', name: 'Revisão' });

    const lanes = store.snapshot().board?.lanes ?? [];
    expect(outcome.kind).toBe('done');
    expect(lanes.at(-1)).toMatchObject({
      title: 'Revisão',
      cards: [],
      page: { kind: 'ready', hasMore: false },
    });
  });

  it('no 412 da coluna, relê as colunas e pede para refazer', async () => {
    const { service, store } = setup();
    await store.load();
    service.failNext('renameColumn', {
      kind: 'conflict',
      status: 412,
      code: 'precondition_failed',
    });

    const outcome = await store.send({
      kind: 'rename-column',
      columnId: 'todo',
      name: 'Fila',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.precondition_failed,
    });
    expect(laneOf(store.snapshot().board, 'todo')?.title).toBe('A fazer');
    expect(methods(service).at(-1)).toBe('viewBoard');
  });

  it('renomeia e remove a coluna com a revisão dela', async () => {
    const { service, store } = setup();
    await store.load();

    await store.send({ kind: 'rename-column', columnId: 'done', name: 'Fim' });
    const removed = await store.send({
      kind: 'remove-column',
      columnId: 'done',
    });

    expect(removed.kind).toBe('done');
    expect(laneOf(store.snapshot().board, 'done')).toBeUndefined();
    expect(service.calls.at(-1)).toMatchObject({
      method: 'removeColumn',
      revision: 2,
    });
  });

  it('recusa remover a coluna com cards', async () => {
    const { store } = setup();
    await store.load();

    const outcome = await store.send({
      kind: 'remove-column',
      columnId: 'todo',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_has_cards,
    });
    expect(laneOf(store.snapshot().board, 'todo')).toBeDefined();
  });

  it('aplica as políticas da coluna e do quadro', async () => {
    const { service, store } = setup();
    await store.load();

    await store.send({
      kind: 'wip-limit',
      columnId: 'todo',
      limit: 5,
      strict: false,
    });
    await store.send({ kind: 'show-column', columnId: 'done', hidden: true });
    await store.send({ kind: 'lock-column', columnId: 'doing', locked: true });
    await store.send({ kind: 'move-column', columnId: 'done', index: 0 });
    await store.send({ kind: 'done-column', columnId: 'done' });
    await store.send({ kind: 'rule', rule: 'childInherits', enabled: true });
    await store.send({ kind: 'code-prefix', codePrefix: 'CMP' });

    const board = store.snapshot().board;
    expect(board?.lanes.map((lane) => lane.id)).toEqual([
      'done',
      'todo',
      'doing',
    ]);
    expect(laneOf(board, 'todo')).toMatchObject({
      wipLimit: 5,
      wipStrict: false,
    });
    expect(laneOf(board, 'done')?.hidden).toBe(true);
    expect(laneOf(board, 'doing')?.locked).toBe(true);
    expect(board?.config).toMatchObject({
      doneLaneId: 'done',
      rules: { childInherits: true },
      keyPrefix: 'CMP',
    });
    expect(service.calls.at(-1)).toMatchObject({
      method: 'changeBoard',
      revision: 3,
    });
  });
});

describe('createCommandBoardStore: releitura e espera', () => {
  it('relê o quadro quando nada espera para ser enviado', async () => {
    const { service, store } = setup();
    await store.load();
    service.editElsewhere('k-a', 'Papel novo');

    const fresh = await store.refresh();

    expect(titlesIn(fresh, 'todo')[0]).toBe('Papel novo');
  });

  it('não relê com intenção esperando, nem quando a leitura falha', async () => {
    const { service, store } = setup();
    await store.load();
    service.failNext('moveCard', { kind: 'timeout' });
    void store.send({ kind: 'move-card', cardId: 'k-a', columnId: 'done' });
    await store.flush();

    const whilePending = await store.refresh();

    expect(whilePending).toBeNull();
    const idle = setup();
    await idle.store.load();
    idle.service.failNext('viewBoard', { kind: 'network' });
    expect(await idle.store.refresh()).toBeNull();
  });

  it('avisa quem acompanha a cada mudança, até deixar de acompanhar', async () => {
    const { store } = setup();
    const listener = vi.fn();
    const stop = store.subscribe(listener);
    await store.load();
    const calls = listener.mock.calls.length;
    stop();

    await store.send({ kind: 'add-column', name: 'Nova' });

    expect(calls).toBeGreaterThan(0);
    expect(listener).toHaveBeenCalledTimes(calls);
  });

  it('não faz nada na nova tentativa sem falha', async () => {
    const { service, store } = setup();
    await store.load();
    const before = service.calls.length;

    store.retry();

    expect(service.calls).toHaveLength(before);
  });

  it('sem gerador de chave, cada intenção leva uma chave aleatória', async () => {
    const service = createFakeBoardService();
    service.seed(SEED);
    const store = createCommandBoardStore({
      api: service,
      workspaceId: 'w-1',
      boardId: 'b-1',
    });
    await store.load();

    await store.send({ kind: 'add-column', name: 'Nova' });

    expect(service.calls.at(-1)?.idempotencyKey).toMatch(/^[0-9a-f-]{36}$/);
  });

  it('no 412 da edição, mantém o card da tela quando a releitura falha', async () => {
    const { service, store } = setup();
    await store.load();
    service.editElsewhere('k-a', 'Papel reciclado');
    service.failNext('viewCard', { kind: 'network' });

    const outcome = await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'Papel A4',
    });

    expect(outcome.kind).toBe('refused');
    expect(titlesIn(store.snapshot().board, 'todo')[0]).toBe('Papel');
  });

  it('termina a espera na hora quando não há envio', async () => {
    const { store } = setup();

    await expect(store.flush()).resolves.toBeUndefined();
  });
});

describe('createCommandBoardStore: antes da leitura', () => {
  it('aceita a intenção e segue sem quadro na tela, porque ainda não há o que mostrar', async () => {
    const { service, store } = setup();

    const outcome = await store.send({ kind: 'add-column', name: 'Revisão' });

    expect(outcome.kind).toBe('done');
    expect(store.snapshot().board).toBeNull();
    expect(methods(service)).toEqual(['addColumn']);
  });
});
