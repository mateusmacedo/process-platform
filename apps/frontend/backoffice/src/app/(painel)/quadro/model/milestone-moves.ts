import { allCards, type Board, type BoardCard, findCard } from './board';
import { sameRun } from './board-processes';
import { moveCard } from './card-moves';
import { milestoneLaneId } from './milestones';
import { bindingOfRun } from './start-bindings';

export interface MilestoneRound {
  /** O quadro de antes da última leva de mudanças. */
  readonly previous: Board;
  readonly current: Board;
}

interface CardInRound {
  readonly round: MilestoneRound;
  readonly card: BoardCard;
}

/** Marco que a execução do card alcançou nesta rodada; o card que não estava nas colunas antes não conta. */
function reachedNow(params: CardInRound): string | undefined {
  const { round, card } = params;
  const reached = card.process?.milestone;
  if (reached === undefined) {
    return undefined;
  }
  const before = findCard({ lanes: round.previous.lanes, cardId: card.id });
  if (!before) {
    return undefined;
  }
  const earlier = before.card.process;
  const alreadyReached =
    sameRun(earlier, card.process) &&
    earlier?.milestone?.count === reached.count;
  return alreadyReached ? undefined : reached.name;
}

interface MoveToLaneParams {
  readonly board: Board;
  readonly cardId: string;
  readonly laneId: string;
}

/**
 * Leva o card para o fim da coluna do marco. Devolve o próprio `board` quando a coluna não existe, quando o card já
 * está nela, e quando a coluna dele ou a de destino está bloqueada. WHY: o limite da coluna não segura este movimento;
 * como todo movimento que não é de pessoa, o card entra e o histórico registra a entrada acima do limite.
 */
function moveToLane(params: MoveToLaneParams): Board {
  const { board, cardId, laneId } = params;
  const target = board.lanes.find((lane) => lane.id === laneId);
  const location = findCard({ lanes: board.lanes, cardId });
  if (!target || !location || location.lane.id === target.id) {
    return board;
  }
  if (target.locked || location.lane.locked) {
    return board;
  }
  const lanes = moveCard({
    lanes: board.lanes,
    cardId,
    toLaneId: target.id,
    toIndex: Number.POSITIVE_INFINITY,
  });
  return { ...board, lanes };
}

/**
 * Reação do vínculo: o card cuja execução acabou de alcançar um marco vai para a coluna que o vínculo liga a ele.
 * Marco sem coluna, ou execução sem vínculo no quadro, não move nada.
 */
export function followMilestones(round: MilestoneRound): Board {
  let board = round.current;
  for (const card of allCards(round.current.lanes)) {
    const milestone = reachedNow({ round, card });
    if (milestone === undefined) {
      continue;
    }
    const binding = bindingOfRun({ board, card });
    if (binding === undefined) {
      continue;
    }
    const laneId = milestoneLaneId({ binding, milestone });
    if (laneId !== undefined) {
      board = moveToLane({ board, cardId: card.id, laneId });
    }
  }
  return board;
}
