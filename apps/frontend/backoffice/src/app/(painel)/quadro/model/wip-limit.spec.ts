import { withActivity } from './activity';
import { activityText } from './activity-text';
import type { Board } from './board';
import { createBoard } from './board-state';
import { toLanes } from './stored-items';

function boardWith(strict: boolean): Board {
  return createBoard({
    lanes: [
      { id: 'todo', title: 'A fazer', cards: [{ id: 'x', title: 'X' }] },
      {
        id: 'doing',
        title: 'Em andamento',
        wipLimit: 1,
        wipStrict: strict ? true : undefined,
        cards: [{ id: 'y', title: 'Y' }],
      },
    ],
  });
}

function moveX(board: Board): Board {
  const [todo, doing] = board.lanes;
  const card = todo?.cards[0];
  if (!todo || !doing || !card) {
    return board;
  }
  return {
    ...board,
    lanes: [
      { ...todo, cards: [] },
      { ...doing, cards: [...doing.cards, card] },
    ],
  };
}

function historyOfX(board: Board): string[] {
  const card = board.lanes
    .flatMap((lane) => lane.cards)
    .find((item) => item.id === 'x');
  return (card?.activity ?? []).map(activityText);
}

describe('entrada acima do limite que bloqueia', () => {
  it('registra no histórico a entrada que passou do limite da coluna que bloqueia', () => {
    const before = boardWith(true);

    const after = withActivity({
      before,
      after: moveX(before),
      at: '2026-11-29T10:00:00Z',
      merge: false,
    });

    expect(historyOfX(after)).toEqual([
      'Movido de A fazer para Em andamento.',
      'Entrou em Em andamento acima do limite da coluna, por regra do quadro ou do processo.',
    ]);
  });

  it('não registra nada a mais quando o limite só avisa', () => {
    const before = boardWith(false);

    const after = withActivity({
      before,
      after: moveX(before),
      at: '2026-11-29T10:00:00Z',
      merge: false,
    });

    expect(historyOfX(after)).toEqual(['Movido de A fazer para Em andamento.']);
  });

  it('lê o bloqueio gravado só junto com o limite', () => {
    const lanes = toLanes([
      { id: 'a', title: 'A', cards: [], wipLimit: 2, wipStrict: true },
      { id: 'b', title: 'B', cards: [], wipStrict: true },
      { id: 'c', title: 'C', cards: [], wipLimit: 2, wipStrict: 'sim' },
    ]);

    expect(lanes?.map((lane) => lane.wipStrict)).toEqual([
      true,
      undefined,
      undefined,
    ]);
  });
});
