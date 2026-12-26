import type { RunData } from '@/shared/api/run-contract';
import { activityActivations } from '@/shared/process/activity-text';
import { childActivations } from '@/shared/process/child-wait';
import { compensationActivations } from '@/shared/process/compensation';
import { incidentActivations } from '@/shared/process/incident-wait';
import type { LinkedRunVersions } from '@/shared/process/use-linked-run-version';

import {
  lastChangeOf,
  type RunSituation,
  type RunSituationParams,
} from './run-situation-model';
import {
  messageActivations,
  runningCause,
  signalActivations,
  timerActivations,
} from './step-waiting-text';
import {
  activitySituation,
  capacitySituation,
  childSituation,
  compensationSituation,
  incidentSituation,
  messageSituation,
  signalSituation,
  timerSituation,
  waitingSituation,
} from './wait-situations';

function savedSituation(): RunSituation {
  return {
    kind: 'saved',
    title: 'Movimento salvo',
    cause: 'Nenhum processo está em curso neste cartão.',
    nextAction:
      'Para começar um processo, leve o cartão à coluna de início de um vínculo ou inicie um processo aqui.',
  };
}

function pendingSituation(): RunSituation {
  return {
    kind: 'start-pending',
    title: 'Início do processo pendente',
    cause:
      'O movimento foi salvo e o quadro pediu o início do processo, que ainda não chegou ao serviço de execuções.',
    nextAction:
      'Aguarde: a seção lê de novo ao voltar para a aba. Se o início demorar, use "Ler de novo".',
  };
}

function endedSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const closing = run.closing;
  const lastChange = closing
    ? {
        at: closing.closedAt,
        text: timelineTextOfClosing(run, params.linkedVersions),
      }
    : lastChangeOf(params.latest);
  if (closing?.cause === 'failed') {
    return {
      kind: 'failed',
      title: 'Falha ao executar',
      cause: closing.reason ?? 'O processo parou por uma falha.',
      lastChange,
      nextAction:
        'Confira o vínculo e a versão do processo e inicie o processo de novo.',
    };
  }
  return {
    kind: 'ended',
    title: 'Movimento salvo',
    cause: timelineTextOfClosing(run, params.linkedVersions),
    lastChange,
    nextAction:
      'Nenhum processo em curso. Inicie outro aqui ou pela coluna de início de um vínculo.',
  };
}

function timelineTextOfClosing(
  run: RunData,
  versions: LinkedRunVersions | undefined,
): string {
  const closing = run.closing;
  if (closing === null) {
    return 'O processo terminou.';
  }
  if (closing.cause === 'cancelled') {
    return closing.reason
      ? `O processo foi cancelado: ${closing.reason}`
      : 'O processo foi cancelado.';
  }
  if (closing.cause === 'migrated') {
    return migratedToText(versions);
  }
  const label = closing.outcome?.label;
  const text =
    closing.termination === undefined
      ? 'O processo terminou'
      : 'Um Fim com término encerrou o processo';
  return label ? `${text}: ${label}.` : `${text}.`;
}

/** O marco pedido ao quadro que ainda espera a resposta dele: o da espera por vaga ou o da etapa que espera o quadro. */
function outstandingMilestone(
  params: RunSituationParams,
  run: RunData,
): string | undefined {
  const wait = params.capacityWait;
  if (wait?.runId === run.runId) {
    return wait.milestone;
  }
  const activation = run.activations.find(
    (item) => item.waiting === 'milestone',
  );
  return activation?.milestone ?? undefined;
}

/** A pausa pedida que ainda não chegou ao ponto seguro: o processo só pausa quando nada espera resposta do quadro. */
function pauseRequestedSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const milestone = outstandingMilestone(params, run);
  const awaiting = milestone
    ? ` Falta o quadro responder ao marco "${milestone}".`
    : '';
  return {
    kind: 'pause-requested',
    title: 'Pausa solicitada',
    cause: `O processo pausa quando as etapas em curso chegarem a um ponto seguro. As etapas já não aceitam decisão.${awaiting}`,
    lastChange: lastChangeOf(params.latest),
    nextAction:
      'Aguarde o ponto seguro: a seção lê de novo ao voltar para a aba.',
  };
}

function resumeRequestedSituation(params: RunSituationParams): RunSituation {
  return {
    kind: 'resume-requested',
    title: 'Retomada solicitada',
    cause:
      'A retomada foi pedida e está a caminho do motor: as etapas voltam a aceitar decisão quando ela for aplicada.',
    lastChange: lastChangeOf(params.latest),
    nextAction: 'Aguarde: a seção lê de novo ao voltar para a aba.',
  };
}

/** As situações que vêm do ciclo de vida e do pedido de controle, que valem mais que o que a etapa espera; `null` sem elas. */
function lifecycleSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation | null {
  const lastChange = lastChangeOf(params.latest);
  if (run.lifecycle === 'cancelling') {
    if (compensationActivations(run).length > 0) {
      return compensationSituation(params, run);
    }
    return {
      kind: 'cancelling',
      title: 'Cancelamento pedido',
      cause: 'O cancelamento foi pedido e está a caminho do motor.',
      lastChange,
      nextAction: 'Aguarde: a seção lê de novo ao voltar para a aba.',
    };
  }
  if (run.pending?.kind === 'resume') {
    return resumeRequestedSituation(params);
  }
  if (run.lifecycle === 'paused') {
    return {
      kind: 'paused',
      title: 'Processo pausado',
      cause: 'Alguém pausou o processo: as etapas não aceitam decisão.',
      lastChange,
      nextAction: 'Retome o processo para as etapas andarem.',
    };
  }
  if (run.pending?.kind === 'pause') {
    return pauseRequestedSituation(params, run);
  }
  return null;
}

function activeSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const requested = lifecycleSituation(params, run);
  if (requested !== null) {
    return requested;
  }
  if (incidentActivations(run).length > 0) {
    return incidentSituation(params, run);
  }
  const wait = params.capacityWait;
  if (wait?.runId === run.runId) {
    return capacitySituation(params, wait);
  }
  if (run.activations.some((item) => item.waiting === 'person')) {
    return waitingSituation(params, run);
  }
  if (signalActivations(run).length > 0) {
    return signalSituation(params, run);
  }
  if (messageActivations(run).length > 0) {
    return messageSituation(params, run);
  }
  if (timerActivations(run).length > 0) {
    return timerSituation(params, run);
  }
  if (childActivations(run).length > 0) {
    return childSituation(params, run);
  }
  if (activityActivations(run).length > 0) {
    return activitySituation(params, run);
  }
  return {
    kind: 'running',
    title: 'Processo em andamento',
    cause: runningCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction: 'Aguarde: a seção lê de novo ao voltar para a aba.',
  };
}

/** A situação do processo do card, com a causa, a última mudança e a próxima ação. */
export function runSituation(params: RunSituationParams): RunSituation {
  const { reserved, run } = params;
  if (run === null) {
    return reserved ? pendingSituation() : savedSituation();
  }
  if (run.lifecycle === 'closed') {
    return endedSituation(params, run);
  }
  const situation = activeSituation(params, run);
  if (run.migratedFrom === undefined || run.migratedFrom === null) {
    return situation;
  }
  return {
    ...situation,
    cause: `${migratedFromText(params.linkedVersions)} ${situation.cause}`,
  };
}

/**
 * WHY: a versão da origem vem da leitura da execução de origem; sem ela (carregando ou falha), o texto diz só a origem.
 */
function migratedFromText(versions: LinkedRunVersions | undefined): string {
  const version = versions?.from ?? null;
  return version === null
    ? 'Migrada de outra execução.'
    : `Migrada da versão ${version}.`;
}

/**
 * WHY: a versão do destino vem da leitura da execução de destino; sem ela (carregando ou falha), o texto diz só que
 * foi migrado.
 */
function migratedToText(versions: LinkedRunVersions | undefined): string {
  const version = versions?.to ?? null;
  return version === null
    ? 'O processo foi migrado para outra execução.'
    : `O processo foi migrado para a versão ${version}.`;
}
