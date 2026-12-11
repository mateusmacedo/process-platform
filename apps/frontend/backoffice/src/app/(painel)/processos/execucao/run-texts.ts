import type { RunData, RunLifecycle } from '@/shared/api/run-contract';

/** Como a tela chama cada ciclo de vida, no filtro e na tabela. */
export const LIFECYCLE_TEXT: Readonly<Record<RunLifecycle, string>> = {
  active: 'Em andamento',
  paused: 'Pausada',
  cancelling: 'Em cancelamento',
  closed: 'Encerrada',
};

/** A situação da execução numa frase curta: o ciclo de vida e, encerrada, como acabou. */
export function runStatusText(run: RunData): string {
  const closing = run.closing;
  if (run.lifecycle !== 'closed' || closing === null) {
    return LIFECYCLE_TEXT[run.lifecycle];
  }
  if (closing.cause === 'failed') {
    return 'Falhou';
  }
  if (closing.cause === 'cancelled') {
    return 'Cancelada';
  }
  return closing.outcome?.label
    ? `Concluída: ${closing.outcome.label}`
    : 'Concluída';
}

/** O nome do processo da execução e a versão em que ela roda. */
export function runProcessText(run: RunData): string {
  return `${run.processName ?? 'Processo'}, versão ${run.processVersion}`;
}
