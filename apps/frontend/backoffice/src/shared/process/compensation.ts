import type { RunActivation, RunData } from '@/shared/api/run-contract';

const UNDO_PREFIX = 'Desfazer: ';

/** As etapas em curso que desfazem uma etapa concluída: as tarefas de compensação do processo cancelado. */
export function compensationActivations(run: RunData): RunActivation[] {
  return run.activations.filter((item) => item.compensationOf !== undefined);
}

/** Se a ativação desfaz uma etapa concluída. */
export function isCompensation(activation: RunActivation): boolean {
  return activation.compensationOf !== undefined;
}

/** O nome da etapa que a compensação desfaz, sem o prefixo que a tarefa de compensação leva no nome. */
export function compensationTarget(activation: RunActivation): string {
  const { stepName } = activation;
  return stepName.startsWith(UNDO_PREFIX)
    ? stepName.slice(UNDO_PREFIX.length)
    : stepName;
}

/** O nome da compensação na tela: "Desfazer: <etapa>". */
export function compensationName(activation: RunActivation): string {
  return `${UNDO_PREFIX}${compensationTarget(activation)}`;
}

/**
 * Se a decisão da etapa está travada pelo estado da execução. A compensação é a exceção: ela só existe com a execução em
 * cancelamento, e é a decisão que a deixa fechar; as outras ficam travadas fora do andamento normal.
 */
export function decisionBlocked(
  run: RunData,
  activation: RunActivation,
): boolean {
  if (isCompensation(activation)) {
    return run.lifecycle !== 'cancelling';
  }
  return run.lifecycle !== 'active' || run.pending !== null;
}
