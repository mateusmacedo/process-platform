import type { BoardLane } from '../model/board';
import { moveIntentOf } from './lanes-move';

function laneOf(id: string, cardIds: readonly string[]): BoardLane {
  return {
    id,
    title: id,
    cards: cardIds.map((cardId) => ({ id: cardId, title: cardId })),
  };
}

const before: readonly BoardLane[] = [
  laneOf('todo', ['a', 'b', 'c']),
  laneOf('doing', ['d']),
  laneOf('done', []),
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
      laneOf('todo', ['b', 'c']),
      laneOf('doing', ['a', 'd']),
      laneOf('done', []),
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
      laneOf('todo', ['a', 'b']),
      laneOf('doing', ['d']),
      laneOf('done', ['c']),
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
      laneOf('todo', ['c', 'a', 'b']),
      laneOf('doing', ['d']),
      laneOf('done', []),
    ];

    expect(moveIntentOf({ before, after })).toEqual({
      kind: 'move-card',
      cardId: 'c',
      columnId: 'todo',
      beforeCardId: 'a',
    });
  });

  it('ignora a coluna nova, que não estava antes', () => {
    const after = [...before, laneOf('extra', ['x'])];

    expect(moveIntentOf({ before, after })).toBeNull();
  });
});
