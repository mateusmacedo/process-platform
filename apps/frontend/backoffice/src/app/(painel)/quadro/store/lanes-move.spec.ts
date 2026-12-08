import type { BoardLane } from '../model/board';
import { moveIntentOf } from './lanes-move';

interface LaneOfParams {
  readonly id: string;
  readonly cardIds: readonly string[];
}

function laneOf({ id, cardIds }: LaneOfParams): BoardLane {
  return {
    id,
    title: id,
    cards: cardIds.map((cardId) => ({ id: cardId, title: cardId })),
  };
}

const before: readonly BoardLane[] = [
  laneOf({ id: 'todo', cardIds: ['a', 'b', 'c'] }),
  laneOf({ id: 'doing', cardIds: ['d'] }),
  laneOf({ id: 'done', cardIds: [] }),
];

describe('moveIntentOf', () => {
  it('não pede nada quando nada mudou de lugar', () => {
    expect(moveIntentOf({ before, after: before })).toBeNull();
  });

  it('pede a coluna no lugar novo quando a ordem das colunas muda', () => {
    const after = [before[2], before[0], before[1]] as readonly BoardLane[];

    expect(moveIntentOf({ before, after })).toEqual({
      kind: 'move-column',
      columnId: 'done',
      index: 0,
    });
  });

  it('pede o card na outra coluna, antes do card que ficou depois dele', () => {
    const after = [
      laneOf({ id: 'todo', cardIds: ['b', 'c'] }),
      laneOf({ id: 'doing', cardIds: ['a', 'd'] }),
      laneOf({ id: 'done', cardIds: [] }),
    ];

    expect(moveIntentOf({ before, after })).toEqual({
      kind: 'move-card',
      cardId: 'a',
      columnId: 'doing',
      beforeCardId: 'd',
    });
  });

  it('pede o card no fim da coluna vazia', () => {
    const after = [
      laneOf({ id: 'todo', cardIds: ['a', 'b'] }),
      laneOf({ id: 'doing', cardIds: ['d'] }),
      laneOf({ id: 'done', cardIds: ['c'] }),
    ];

    expect(moveIntentOf({ before, after })).toEqual({
      kind: 'move-card',
      cardId: 'c',
      columnId: 'done',
      beforeCardId: undefined,
    });
  });

  it('pede o card reordenado dentro da própria coluna', () => {
    const after = [
      laneOf({ id: 'todo', cardIds: ['c', 'a', 'b'] }),
      laneOf({ id: 'doing', cardIds: ['d'] }),
      laneOf({ id: 'done', cardIds: [] }),
    ];

    expect(moveIntentOf({ before, after })).toEqual({
      kind: 'move-card',
      cardId: 'c',
      columnId: 'todo',
      beforeCardId: 'a',
    });
  });

  it('ignora a coluna nova, que não estava antes', () => {
    const after = [...before, laneOf({ id: 'extra', cardIds: ['x'] })];

    expect(moveIntentOf({ before, after })).toBeNull();
  });
});
