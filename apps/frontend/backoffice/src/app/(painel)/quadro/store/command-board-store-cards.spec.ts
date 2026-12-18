import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  LIMITED_BOARD_SEED,
  laneOf,
  methods,
  setupStore,
  titlesIn,
} from './command-store-test-kit';

describe('createCommandBoardStore: cards e colunas', () => {
  it('cria o card no fim da coluna e devolve o id que o serviço deu', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    const outcome = await store.send({
      kind: 'add-card',
      columnId: 'done',
      title: 'Mesa',
    });

    expect(outcome.kind).toBe('done');
    const created = outcome.kind === 'done' ? outcome.createdId : undefined;
    const lane = laneOf({ board: store.snapshot().board, laneId: 'done' });
    expect(lane?.cards.map((card) => card.id)).toEqual([created]);
    expect(lane?.cardCount).toBe(1);
  });

  it('edita o card com a revisão lida em If-Match', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'Papel A4',
      description: 'Resma',
    });

    expect(titlesIn({ board: store.snapshot().board, laneId: 'todo' })[0]).toBe(
      'Papel A4',
    );
    expect(service.calls.at(-1)).toMatchObject({
      method: 'editCard',
      revision: 1,
    });
  });

  it('no 412 da edição, relê o card e pede para refazer', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.editElsewhere({ cardId: 'k-a', title: 'Papel reciclado' });

    const outcome = await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'Papel A4',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.precondition_failed,
    });
    expect(titlesIn({ board: store.snapshot().board, laneId: 'todo' })[0]).toBe(
      'Papel reciclado',
    );
    expect(methods(service).at(-1)).toBe('viewCard');
  });

  it('acrescenta a coluna no fim, já lida', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);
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
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.failNext({
      method: 'renameColumn',
      failure: {
        kind: 'conflict',
        status: 412,
        code: 'precondition_failed',
      },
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
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' })?.title,
    ).toBe('A fazer');
    expect(methods(service).at(-1)).toBe('viewBoard');
  });

  it('renomeia e remove a coluna com a revisão dela', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    await store.send({ kind: 'rename-column', columnId: 'done', name: 'Fim' });
    const removed = await store.send({
      kind: 'remove-column',
      columnId: 'done',
    });

    expect(removed.kind).toBe('done');
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'done' }),
    ).toBeUndefined();
    expect(service.calls.at(-1)).toMatchObject({
      method: 'removeColumn',
      revision: 2,
    });
  });

  it('recusa remover a coluna com cards', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    const outcome = await store.send({
      kind: 'remove-column',
      columnId: 'todo',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_has_cards,
    });
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' }),
    ).toBeDefined();
  });

  it('aplica as políticas da coluna e do quadro', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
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
    await store.send({
      kind: 'rule',
      rule: 'parentWaitsChildren',
      enabled: true,
    });
    await store.send({ kind: 'code-prefix', codePrefix: 'CMP' });

    const board = store.snapshot().board;
    expect(board?.lanes.map((lane) => lane.id)).toEqual([
      'done',
      'todo',
      'doing',
    ]);
    expect(laneOf({ board, laneId: 'todo' })).toMatchObject({
      wipLimit: 5,
      wipStrict: false,
    });
    expect(laneOf({ board, laneId: 'done' })?.hidden).toBe(true);
    expect(laneOf({ board, laneId: 'doing' })?.locked).toBe(true);
    expect(board?.config).toMatchObject({
      doneLaneId: 'done',
      rules: { parentWaitsChildren: true },
      keyPrefix: 'CMP',
    });
    expect(service.calls.at(-1)).toMatchObject({
      method: 'changeBoard',
      revision: 3,
    });
  });
});
