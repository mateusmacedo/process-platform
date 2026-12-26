import type {
  PendingKind,
  RunData,
  RunLifecycle,
} from '@/shared/api/run-contract';
import { compensationActivations } from '@/shared/process/compensation';

/** Como a tela chama cada ciclo de vida, no filtro e na tabela. */
export const LIFECYCLE_TEXT: Readonly<Record<RunLifecycle, string>> = {
  active: 'Em andamento',
  paused: 'Pausada',
  cancelling: 'Em cancelamento',
  closed: 'Encerrada',
};

/** O pedido de pausar ou retomar que o motor ainda não confirmou; o de cancelar já aparece como "Em cancelamento". */
const REQUESTED_TEXT: Readonly<Partial<Record<PendingKind, string>>> = {
  pause: 'Pausa solicitada',
  resume: 'Retomada solicitada',
};

/**
 * Em andamento com uma etapa parada num incidente, a execução precisa de intervenção; em cancelamento com compensações
 * em curso, desfaz etapas; nos outros ciclos, vale o ciclo.
 */
function openStatusText(run: RunData): string {
  const stopped = run.activations.some((item) => item.waiting === 'incident');
  if (run.lifecycle === 'active' && stopped) {
    return 'Precisa de intervenção';
  }
  const undoing = compensationActivations(run).length > 0;
  if (run.lifecycle === 'cancelling' && undoing) {
    return 'Desfazendo etapas';
  }
  return LIFECYCLE_TEXT[run.lifecycle];
}

/**
 * A situação da execução numa frase curta: o ciclo de vida, o pedido de pausar ou retomar que ainda não se completou,
 * a etapa parada que precisa de intervenção e, encerrada, como acabou.
 */
export function runStatusText(run: RunData): string {
  const closing = run.closing;
  if (run.lifecycle !== 'closed' || closing === null) {
    const requested = run.pending && REQUESTED_TEXT[run.pending.kind];
    return requested ?? openStatusText(run);
  }
  if (closing.cause === 'failed') {
    return 'Falhou';
  }
  if (closing.cause === 'cancelled') {
    return 'Cancelada';
  }
  if (closing.cause === 'migrated') {
    return 'Migrada para outra execução';
  }
  const text =
    closing.termination === undefined ? 'Concluída' : 'Encerrada por término';
  return closing.outcome?.label ? `${text}: ${closing.outcome.label}` : text;
}

/** O nome do processo da execução e a versão em que ela roda. */
export function runProcessText(run: RunData): string {
  return `${run.processName ?? 'Processo'}, versão ${run.processVersion}`;
}
