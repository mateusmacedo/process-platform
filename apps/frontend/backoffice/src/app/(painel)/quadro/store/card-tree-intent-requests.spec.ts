import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  boardWithTodo,
  cardOnScreen,
  idsIn,
  laneOf,
  loadedStore,
  methodsSince,
  OTHER_BOARD_SEED,
} from './command-store-test-kit';

describe('sendCardChangeIntent: posição do card', () => {
  it('liga o card ao pai e relê o pai com a contagem de filhos', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: 'k-b' });

    const board = store.snapshot().board;
    expect(cardOnScreen({ board, cardId: 'k-a' })?.parentId).toBe('k-b');
    expect(cardOnScreen({ board, cardId: 'k-b' })?.children).toEqual({
      total: 1,
      done: 0,
    });
    expect(methodsSince({ service, after: before })).toEqual([
      'chooseParent',
      'viewCard',
    ]);
  });

  it('troca o pai e relê o pai de antes e o de agora', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel', parentId: 'k-b' },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: 'k-c' });

    const board = store.snapshot().board;
    expect(cardOnScreen({ board, cardId: 'k-b' })?.children?.total).toBe(0);
    expect(cardOnScreen({ board, cardId: 'k-c' })?.children?.total).toBe(1);
    expect(methodsSince({ service, after: before })).toEqual([
      'chooseParent',
      'viewCard',
      'viewCard',
    ]);
  });

  it('solta o card do pai e relê só o pai de antes', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel', parentId: 'k-b' },
        { id: 'k-b', title: 'Toner' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: null });

    const board = store.snapshot().board;
    expect(cardOnScreen({ board, cardId: 'k-a' })?.parentId).toBeUndefined();
    expect(cardOnScreen({ board, cardId: 'k-b' })?.children?.total).toBe(0);
    expect(methodsSince({ service, after: before })).toEqual([
      'chooseParent',
      'viewCard',
    ]);
  });

  it('recusa tornar o card pai de si mesmo ou de um descendente', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner', parentId: 'k-a' },
      ]),
    );

    const outcome = await store.send({
      kind: 'parent',
      cardId: 'k-a',
      parentId: 'k-b',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });

  it('põe e tira o bloqueio do card', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'blocker',
      cardId: 'k-a',
      blockerId: 'k-b',
      on: true,
    });
    const blocked = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.blockedBy;
    await store.send({
      kind: 'blocker',
      cardId: 'k-a',
      blockerId: 'k-b',
      on: false,
    });

    expect(blocked).toEqual(['k-b']);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.blockedBy,
    ).toEqual([]);
  });

  it('recusa o bloqueio por card que não é do quadro', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'blocker',
      cardId: 'k-a',
      blockerId: 'k-x',
      on: true,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });

  it('relaciona o card com o de outro quadro e desfaz a relação', async () => {
    const { service, store } = await loadedStore();
    service.seed(OTHER_BOARD_SEED);

    await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-x',
      on: true,
    });
    const related = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.relatedCardIds;
    await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-x',
      on: false,
    });

    expect(related).toEqual(['k-x']);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.relatedCardIds,
    ).toEqual([]);
  });

  it('recusa relacionar o card com outro do mesmo quadro', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-b',
      on: true,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });
});

describe('sendCardChangeIntent: arquivar e restaurar', () => {
  const FAMILY = boardWithTodo([
    { id: 'k-a', title: 'Papel' },
    { id: 'k-b', title: 'Toner', parentId: 'k-a' },
    { id: 'k-c', title: 'Caneta' },
  ]);

  it('arquiva o card com os descendentes e relê as colunas para a contagem', async () => {
    const { service, store } = await loadedStore(FAMILY);
    const before = service.calls.length;

    const outcome = await store.send({ kind: 'archive-card', cardId: 'k-a' });

    const board = store.snapshot().board;
    expect(outcome.kind).toBe('done');
    expect(idsIn({ board, laneId: 'todo' })).toEqual(['k-c']);
    expect(laneOf({ board, laneId: 'todo' })?.cardCount).toBe(1);
    expect(methodsSince({ service, after: before })).toEqual([
      'archiveCard',
      'viewBoard',
    ]);
  });

  it('arquiva o filho e relê as colunas e o pai, que fica sem filhos', async () => {
    const { service, store } = await loadedStore(FAMILY);
    const before = service.calls.length;

    await store.send({ kind: 'archive-card', cardId: 'k-b' });

    const board = store.snapshot().board;
    expect(idsIn({ board, laneId: 'todo' })).toEqual(['k-a', 'k-c']);
    expect(cardOnScreen({ board, cardId: 'k-a' })?.children?.total).toBe(0);
    expect(methodsSince({ service, after: before })).toEqual([
      'archiveCard',
      'viewBoard',
      'viewCard',
    ]);
  });

  it('restaura o card com os descendentes e relê o quadro inteiro', async () => {
    const { service, store } = await loadedStore(FAMILY);
    await store.send({ kind: 'archive-card', cardId: 'k-a' });
    const before = service.calls.length;

    await store.send({ kind: 'restore-card', cardId: 'k-a' });

    const board = store.snapshot().board;
    expect(idsIn({ board, laneId: 'todo' })).toEqual(['k-c', 'k-a', 'k-b']);
    expect(laneOf({ board, laneId: 'todo' })?.cardCount).toBe(3);
    expect(cardOnScreen({ board, cardId: 'k-a' })?.children?.total).toBe(1);
    expect(methodsSince({ service, after: before })).toEqual([
      'restoreCard',
      'viewBoard',
      'listCards',
      'listCards',
      'listCards',
    ]);
  });

  it('recusa restaurar o card que não está arquivado', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({ kind: 'restore-card', cardId: 'k-a' });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });
});
