import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  boardWithTodo,
  cardOnScreen,
  idsIn,
  laneOf,
  loadedStore,
  methodsSince,
  titlesIn,
} from './command-store-test-kit';

describe('sendCardChangeIntent: copiar', () => {
  it('põe a cópia logo abaixo do original e não relê nada', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-b' });

    const copyId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const board = store.snapshot().board;
    expect(idsIn({ board, laneId: 'todo' })).toEqual([
      'k-a',
      'k-b',
      copyId,
      'k-c',
    ]);
    expect(titlesIn({ board, laneId: 'todo' })).toEqual([
      'Papel',
      'Toner',
      'Toner (cópia)',
      'Caneta',
    ]);
    expect(laneOf({ board, laneId: 'todo' })?.cardCount).toBe(4);
    expect(methodsSince({ service, after: before })).toEqual(['copyCard']);
  });

  it('copia o filho e relê o pai, que ganha um filho', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner', parentId: 'k-a' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'copy-card', cardId: 'k-b' });

    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.children
        ?.total,
    ).toBe(2);
    expect(methodsSince({ service, after: before })).toEqual([
      'copyCard',
      'viewCard',
    ]);
  });

  it('copia o card com filhos e relê o quadro, porque só a cópia do escolhido volta', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner', parentId: 'k-a' },
        { id: 'k-c', title: 'Caneta' },
      ]),
    );
    const before = service.calls.length;

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-a' });

    const copyId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const board = store.snapshot().board;
    const todo = laneOf({ board, laneId: 'todo' })?.cards ?? [];
    expect(todo.map((card) => card.title)).toEqual([
      'Papel',
      'Papel (cópia)',
      'Toner',
      'Toner',
      'Caneta',
    ]);
    expect(
      cardOnScreen({ board, cardId: copyId as string })?.children?.total,
    ).toBe(1);
    expect(
      todo.filter((card) => card.parentId === copyId).map((card) => card.title),
    ).toEqual(['Toner']);
    expect(methodsSince({ service, after: before })).toEqual([
      'copyCard',
      'viewBoard',
      'listCards',
      'listCards',
      'listCards',
    ]);
  });

  it('copia o card que a tela ainda não leu e põe a cópia no fim da coluna', async () => {
    const { service, store } = await loadedStore();
    service.setPageSize(2);
    await store.load();

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-c' });

    const copyId = outcome.kind === 'done' ? outcome.createdId : undefined;
    expect(idsIn({ board: store.snapshot().board, laneId: 'todo' })).toEqual([
      'k-a',
      'k-b',
      copyId,
    ]);
  });

  it('recusa copiar o card arquivado', async () => {
    const { store } = await loadedStore();
    await store.send({ kind: 'archive-card', cardId: 'k-a' });

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-a' });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });
});
