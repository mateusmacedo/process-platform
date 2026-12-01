import { type ActiveStep, activeSteps } from '@/shared/process/engine-active';
import { type Board, type BoardCard, findCard } from './board';
import { planFor } from './board-processes';

/** A etapa que o card executa para o processo de outro card. */
export interface DelegatedStep {
  /** Card dono do processo. */
  readonly owner: BoardCard;
  /** A ficha, a etapa e o que dá para fazer nela, como o motor informa. */
  readonly active: ActiveStep;
}

export interface DelegatedStepParams {
  readonly board: Board;
  /** Card filho que executa a etapa. */
  readonly card: BoardCard;
}

/**
 * A etapa entregue ao card, enquanto a ligação vale: o card dono está nas colunas, a execução dele está em andamento
 * e a ficha continua entregue a este card.
 */
export function delegatedStepOf(
  params: DelegatedStepParams,
): DelegatedStep | undefined {
  const { board, card } = params;
  const link = card.stepOf;
  if (link === undefined) {
    return undefined;
  }
  const owner = findCard({ lanes: board.lanes, cardId: link.cardId })?.card;
  const run = owner?.process;
  if (owner === undefined || run === undefined) {
    return undefined;
  }
  const plan = planFor({ board, run });
  if (plan === undefined) {
    return undefined;
  }
  const active = activeSteps({ plan, run }).find(
    (candidate) =>
      candidate.token.id === link.tokenId &&
      candidate.token.delegateId === card.id,
  );
  return active === undefined ? undefined : { owner, active };
}

/** Diz se a etapa pede algo que só uma pessoa dá: uma escolha ou um campo obrigatório. */
export function needsInput(active: ActiveStep): boolean {
  if (active.resolution !== 'complete') {
    return true;
  }
  const fields = active.step.fields ?? [];
  return fields.some((field) => field.required);
}
