import type { BoardPair } from './activity-changes';
import {
  allCards,
  type Board,
  type BoardCard,
  type BoardLane,
  type BoardRules,
} from './board';
import { delegatedStepOf, needsInput } from './delegated-step';
import { doneLaneOf, enteredDone } from './done-lane';
import { stepName } from './process-text';

/** O card que entrou na coluna de conclusão, com o quadro e a coluna de depois da mudança. */
interface Entry {
  readonly board: Board;
  readonly done: BoardLane;
  readonly card: BoardCard;
}

/** Cards que estão no quadro, fora da coluna de conclusão. */
function pendingCards(entry: Entry): readonly BoardCard[] {
  const concluded = new Set(entry.done.cards.map((card) => card.id));
  return allCards(entry.board.lanes).filter((card) => !concluded.has(card.id));
}

function processRefusal(entry: Entry): string | undefined {
  const { card, done } = entry;
  if (card.process?.status !== 'running') {
    return undefined;
  }
  return `O card ${card.title} tem o processo ${card.process.name} em andamento: conclua ou cancele o processo antes de levar o card para ${done.title}.`;
}

function childrenRefusal(entry: Entry): string | undefined {
  const { card, done } = entry;
  const pending = pendingCards(entry).filter(
    (candidate) => candidate.parentId === card.id,
  );
  if (pending.length === 0) {
    return undefined;
  }
  const children =
    pending.length === 1 ? '1 filho' : `${pending.length} filhos`;
  return `O card ${card.title} tem ${children} fora de ${done.title}: conclua os filhos antes de levar o card para lá.`;
}

function blockersRefusal(entry: Entry): string | undefined {
  const { card, done } = entry;
  const blockerIds = new Set(card.blockedBy);
  const pending = pendingCards(entry).filter((candidate) =>
    blockerIds.has(candidate.id),
  );
  if (pending.length === 0) {
    return undefined;
  }
  const titles = pending.map((blocker) => blocker.title).join(', ');
  return `O card ${card.title} está bloqueado por ${titles}: conclua o que o bloqueia antes de levar o card para ${done.title}.`;
}

/** O card que executa uma etapa que ainda pede escolha ou campo obrigatório não é dado por concluído. */
function stepRefusal(entry: Entry): string | undefined {
  const { board, card, done } = entry;
  const delegated = delegatedStepOf({ board, card });
  if (delegated === undefined || !needsInput(delegated.active)) {
    return undefined;
  }
  const step = stepName(delegated.active.step.label);
  return `O card ${card.title} executa a etapa ${step} de ${delegated.owner.title}, que ainda pede dados: resolva a etapa no card antes de levá-lo para ${done.title}.`;
}

interface RuledEntry extends Entry {
  readonly rules: BoardRules;
}

/** Motivo que impede o card de entrar na coluna de conclusão, pelas regras ligadas no quadro; o primeiro que houver. */
function entryRefusal(params: RuledEntry): string | undefined {
  const { rules } = params;
  const process = rules.doneWaitsProcess ? processRefusal(params) : undefined;
  const children = rules.parentWaitsChildren
    ? childrenRefusal(params)
    : undefined;
  const blockers = rules.doneWaitsBlockers
    ? blockersRefusal(params)
    : undefined;
  return process ?? children ?? blockers;
}

/**
 * Motivo, em uma frase para a tela, que faz o quadro recusar a mudança: algum card entrou na coluna de conclusão
 * executando uma etapa que ainda pede dados ou, com a regra correspondente ligada, com processo em andamento, com
 * filho fora dela ou com bloqueador pendente. `undefined` quando a mudança pode seguir.
 */
export function doneRefusal(pair: BoardPair): string | undefined {
  const board = pair.after;
  const done = doneLaneOf(board);
  if (!done) {
    return undefined;
  }
  const { rules } = board.config;
  for (const card of enteredDone(pair)) {
    const entry = { board, done, card };
    const byRules = rules ? entryRefusal({ ...entry, rules }) : undefined;
    const refusal = stepRefusal(entry) ?? byRules;
    if (refusal) {
      return refusal;
    }
  }
  return undefined;
}
