import type { BoardPair } from './activity-changes';
import type { Board, BoardCard, BoardStartBinding } from './board';
import { activeBindings, bindingsOfCard } from './start-bindings';

interface GuardOfParams {
  readonly board: Board;
  readonly card: BoardCard;
  readonly laneId: string;
}

/** O vínculo que protege a coluna para o card: o primeiro, entre os que valem para ele, que a lista. */
function guardOf(params: GuardOfParams): BoardStartBinding | undefined {
  const { board, card, laneId } = params;
  return bindingsOfCard({ board, card }).find((binding) =>
    binding.guardedLaneIds?.includes(laneId),
  );
}

function hasGuards(board: Board): boolean {
  return activeBindings(board).some(
    (binding) => (binding.guardedLaneIds ?? []).length > 0,
  );
}

/** Coluna em que cada card estava. */
function laneOfCards(board: Board): ReadonlyMap<string, string> {
  const laneOf = new Map<string, string>();
  for (const lane of board.lanes) {
    for (const card of lane.cards) {
      laneOf.set(card.id, lane.id);
    }
  }
  return laneOf;
}

function archivedIds(board: Board): ReadonlySet<string> {
  const ids = new Set<string>();
  for (const entry of board.archive) {
    for (const archived of entry.cards) {
      ids.add(archived.card.id);
    }
  }
  return ids;
}

/**
 * Motivo, em uma frase para a tela, que faz o quadro recusar a mudança: uma pessoa pôs numa coluna protegida um card
 * do tipo do vínculo, movendo ou criando. `undefined` quando a mudança pode seguir. WHY: a guarda olha a mudança
 * pedida, antes das reações do quadro, então o movimento do processo e o das regras passam. O card que volta do
 * arquivo passa também, senão o card concluído e arquivado não voltaria mais; e o card criado por um processo para
 * executar uma etapa, porque é levando-o à coluna de conclusão que a etapa se conclui.
 */
export function guardRefusal(pair: BoardPair): string | undefined {
  const { before, after } = pair;
  if (!hasGuards(after)) {
    return undefined;
  }
  const previousLane = laneOfCards(before);
  const restored = archivedIds(before);
  for (const lane of after.lanes) {
    for (const card of lane.cards) {
      const entered = previousLane.get(card.id) !== lane.id;
      if (!entered || restored.has(card.id) || card.stepOf !== undefined) {
        continue;
      }
      const guard = guardOf({ board: after, card, laneId: lane.id });
      if (guard !== undefined) {
        return `A coluna ${lane.title} é protegida: o card ${card.title} só entra nela levado pelo processo ${guard.process.name}.`;
      }
    }
  }
  return undefined;
}
