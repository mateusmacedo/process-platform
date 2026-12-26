/** O que um Fim de término encerrou, em palavras: as mesmas na simulação, na linha do tempo e no diagrama da execução. */
import { cancelledItemsText } from './boundary-text';

export interface TerminationCounts {
  /** As etapas que estavam abertas. */
  readonly steps: number;
  /** Os itens do "para cada" que não terminaram. */
  readonly items: number;
  /** As atividades automáticas em curso. */
  readonly activities: number;
  /** Os caminhos que ainda não tinham chegado à etapa seguinte. */
  readonly arrivals: number;
}

const NOTHING_OPEN = 'Nada mais estava aberto.';

function stepsText(count: number): string | null {
  if (count === 0) {
    return null;
  }
  return count === 1
    ? '1 etapa aberta foi encerrada.'
    : `${count} etapas abertas foram encerradas.`;
}

function arrivalsText(count: number): string | null {
  if (count === 0) {
    return null;
  }
  return count === 1
    ? '1 caminho que estava a caminho da próxima etapa não seguiu.'
    : `${count} caminhos que estavam a caminho da próxima etapa não seguiram.`;
}

/** WHY: o término não desfaz; a chamada que já saiu pode ter tido efeito no outro sistema. */
function activitiesText(count: number): string | null {
  if (count === 0) {
    return null;
  }
  return count === 1
    ? '1 atividade automática em curso foi cancelada, e o efeito dela pode ter ocorrido.'
    : `${count} atividades automáticas em curso foram canceladas, e o efeito delas pode ter ocorrido.`;
}

/** Uma frase por tipo de coisa que o término encerrou. */
export function terminationDetails(
  counts: TerminationCounts,
): readonly string[] {
  const details = [
    stepsText(counts.steps),
    cancelledItemsText(counts.items),
    arrivalsText(counts.arrivals),
    activitiesText(counts.activities),
  ].filter((detail) => detail !== null);
  return details.length === 0 ? [NOTHING_OPEN] : details;
}

export interface TerminationParams {
  /** O nome do Fim de término. */
  readonly end: string;
  /** O nome do subprocesso encerrado; sem ele, o término é do processo inteiro. */
  readonly scope: string | undefined;
}

/** "Pedido recusado: término, encerrou tudo no subprocesso Conferência." */
export function terminationText({ end, scope }: TerminationParams): string {
  return `${end}: término, encerrou tudo ${terminationReach(scope)}.`;
}

/** Até onde o término chegou, "no processo" ou "no subprocesso Conferência". */
export function terminationReach(scope: string | undefined): string {
  return scope === undefined ? 'no processo' : `no subprocesso ${scope}`;
}
