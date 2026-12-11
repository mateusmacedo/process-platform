import type { Board, BoardCard, BoardRules } from './board';
import { createBoard } from './board-state';

/** Instante das mudanças nos testes do quadro. */
export const CHANGED_AT = '2026-11-26T12:00:00.000Z';

/** Coluna de conclusão dos quadros de teste. */
export const DONE_LANE = 'done';

export interface TestBoardParams {
  /** Cards da coluna `todo` (A fazer). */
  readonly todo?: readonly BoardCard[];
  /** Cards da coluna `doing` (Em andamento). */
  readonly doing?: readonly BoardCard[];
  /** Cards da coluna de conclusão `done` (Concluído). */
  readonly done?: readonly BoardCard[];
  readonly rules?: BoardRules;
  /** Tira a coluna de conclusão da configuração. */
  readonly withoutDoneLane?: boolean;
}

/** Quadro de três colunas, com a última como coluna de conclusão. */
export function testBoard(params: TestBoardParams = {}): Board {
  return createBoard({
    lanes: [
      { id: 'todo', title: 'A fazer', cards: params.todo ?? [] },
      { id: 'doing', title: 'Em andamento', cards: params.doing ?? [] },
      { id: DONE_LANE, title: 'Concluído', cards: params.done ?? [] },
    ],
    config: {
      keyPrefix: 'QD',
      doneLaneId: params.withoutDoneLane ? undefined : DONE_LANE,
      rules: params.rules,
    },
  });
}

export interface CardOfParams {
  readonly board: Board;
  readonly cardId: string;
}

/** O card do quadro; falha o teste quando ele não está nas colunas. */
export function cardOf(params: CardOfParams): BoardCard {
  const { board, cardId } = params;
  for (const lane of board.lanes) {
    const card = lane.cards.find((candidate) => candidate.id === cardId);
    if (card) {
      return card;
    }
  }
  throw new Error(`Card ${cardId} fora das colunas.`);
}

export interface LaneCardIdsParams {
  readonly board: Board;
  readonly laneId: string;
}

/** Ids dos cards da coluna. */
export function laneCardIds(params: LaneCardIdsParams): readonly string[] {
  const lane = params.board.lanes.find((item) => item.id === params.laneId);
  return lane?.cards.map((card) => card.id) ?? [];
}
