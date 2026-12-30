import type { TimelineEntry } from '@/shared/api/run-contract';
import {
  activityCompletedText,
  activityStartedText,
  activityWithdrawnText,
} from './activity-text';
import { AD_HOC_TEXTS } from './ad-hoc-timeline-text';
import { recordedClockResolution } from './boundary-incident-text';
import {
  activityCancelledText,
  boundaryTriggeredText,
} from './boundary-timeline-text';
import { CANDIDATE_GAP_TEXTS } from './candidate-gaps-text';
import {
  errorCaughtText,
  errorPropagatedText,
  errorThrownText,
} from './error-timeline-text';
import {
  EVENT_RACE_DECIDED,
  raceDecidedText,
} from './event-race-timeline-text';
import {
  escalationCaughtText,
  escalationPropagatedText,
  escalationThrownText,
  escalationUnresolvedText,
  signalCaughtText,
  signalThrownText,
} from './event-timeline-text';
import {
  INCIDENT_CAUSE_SHORT,
  RESOLUTION_ASKED_TEXT,
  RESOLUTION_DONE_TEXT,
} from './incident-text';
import { MESSAGE_TEXTS } from './message-timeline-text';
import { milestoneRefusalText } from './milestone-refusals';
import { formatMoment } from './process-moment';
import { COMPLETION_CONDITION, DISMISSED_TASK_TEXT } from './repetition-text';
import { REPETITION_TEXTS } from './repetition-timeline-text';
import {
  INPUTS_RECEIVED,
  inputsReceivedText,
  START_TAKEN,
  startedEntryText,
  startTakenText,
} from './run-start-text';
import { isFilledText, isRecord } from './stored-values';
import {
  scopeTerminatedText,
  terminationCause,
} from './termination-timeline-text';
import { EVENT_RACE_LOST, withdrawalText } from './wait-withdrawals';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function stepOf(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  return textOf(stepName) || textOf(step) || 'sem nome';
}

function withReason(text: string, reason: unknown): string {
  const shown = textOf(reason);
  return shown === '' ? text : `${text}: ${shown}`;
}

function startedText(entry: TimelineEntry): string {
  const origin = textOf(entry.body.migratedFrom);
  if (origin !== '') {
    return `Iniciada por migração da execução ${origin}`;
  }
  return startedEntryText(entry);
}

function decidedText(entry: TimelineEntry): string {
  const exits = entry.body.exits;
  const count = Array.isArray(exits) ? exits.length : 0;
  const path = count > 1 ? ', por mais de um caminho' : '';
  return `Etapa "${stepOf(entry)}" resolvida${path}`;
}

function settledText(entry: TimelineEntry): string {
  const milestone = textOf(entry.body.milestone);
  if (entry.body.result === 'applied') {
    return `Marco "${milestone}" aplicado: o cartão mudou de coluna`;
  }
  const reason = textOf(entry.body.reason);
  return withReason(
    `Marco "${milestone}" recusado pelo quadro`,
    milestoneRefusalText(reason) ?? reason,
  );
}

function closedText(entry: TimelineEntry): string {
  const { cause, outcome, reason } = entry.body;
  if (cause === 'cancelled') {
    return withReason('Processo cancelado', reason);
  }
  if (cause === 'failed') {
    return withReason('Falha ao executar', reason);
  }
  if (cause === 'migrated') {
    return 'Processo migrado para outra execução';
  }
  const label = isRecord(outcome) ? textOf(outcome.label) : '';
  const terminated = terminationCause(entry);
  const text =
    terminated === null
      ? 'Processo concluído'
      : `Processo encerrado ${terminated}`;
  return withReason(text, label);
}

function migrationRequestedText(entry: TimelineEntry): string {
  const requester = textOf(entry.body.requestedBy);
  return requester === ''
    ? 'Migração pedida'
    : `Migração pedida por ${requester}`;
}

function migratedText(entry: TimelineEntry): string {
  const version = entry.body.toVersion;
  const target = textOf(entry.body.migratedTo);
  const versionShown = typeof version === 'number' ? ` ${version}` : '';
  return target === ''
    ? `Migrada para a versão${versionShown}`
    : `Migrada para a versão${versionShown}, execução ${target}`;
}

const TASK_WITHDRAWALS: Readonly<Record<string, string>> = {
  interrupted: 'Etapa interrompida por um evento de borda ou pelo prazo',
  terminated:
    'Etapa encerrada: um Fim com término encerrou o que ainda estava aberto',
  cancelled: 'Atividade avulsa cancelada',
  [COMPLETION_CONDITION]: DISMISSED_TASK_TEXT,
  [EVENT_RACE_LOST]: 'Etapa fechada: outro evento da decisão ocorreu primeiro',
};

function withdrawnText(entry: TimelineEntry): string {
  return (
    TASK_WITHDRAWALS[textOf(entry.body.reason)] ??
    'Etapa fechada: o caminho dela terminou'
  );
}

/** NOTE: só o término é dito no temporizador; nos outros motivos, o fato da borda, da etapa ou da decisão por evento já diz o que houve. */
function timerWithdrawnText(entry: TimelineEntry): string {
  const { reason } = entry.body;
  const text = 'Temporizador retirado';
  return reason === 'terminated' ? withdrawalText(text, reason) : text;
}

function rejectedText(entry: TimelineEntry): string {
  return withReason('O processo recusou a decisão', entry.body.message);
}

function timerStartedText(entry: TimelineEntry): string {
  const { dueAt } = entry.body;
  const due = typeof dueAt === 'string' ? formatMoment(dueAt) : '';
  return due === ''
    ? 'Temporizador iniciado'
    : `Temporizador iniciado, vence em ${due}`;
}

function signalRequestedText(entry: TimelineEntry): string {
  const eventName = textOf(entry.body.eventName);
  return eventName === ''
    ? 'Sinal registrado'
    : `Sinal registrado: ${eventName}`;
}

function signalWaitStartedText(entry: TimelineEntry): string {
  const eventName = textOf(entry.body.eventName);
  const waited = eventName === '' ? 'um sinal' : `o evento ${eventName}`;
  const { dueAt } = entry.body;
  const due = typeof dueAt === 'string' ? formatMoment(dueAt) : '';
  const text = `Etapa "${stepOf(entry)}" esperando ${waited}`;
  return due === '' ? text : `${text}, prazo até ${due}`;
}

const SIGNAL_REJECTIONS: Readonly<Record<string, string>> = {
  run_closed: 'a execução já estava encerrada',
  activation_not_waiting: 'a etapa não esperava mais este evento',
};

function signalRejectedText(entry: TimelineEntry): string {
  const reason = SIGNAL_REJECTIONS[textOf(entry.body.reason)];
  return reason === undefined ? 'Sinal recusado' : `Sinal recusado: ${reason}`;
}

const INCIDENT_CAUSES: Readonly<Record<string, string>> = INCIDENT_CAUSE_SHORT;

function incidentOpenedText(entry: TimelineEntry): string {
  const text = `Etapa "${stepOf(entry)}" precisa de intervenção`;
  const cause = INCIDENT_CAUSES[textOf(entry.body.cause)];
  return cause === undefined ? text : `${text}: ${cause}`;
}

const INCIDENT_RESOLUTIONS: Readonly<Record<string, string>> =
  RESOLUTION_DONE_TEXT;

function incidentResolvedText(entry: TimelineEntry): string {
  const done =
    recordedClockResolution(entry.body)?.done ??
    INCIDENT_RESOLUTIONS[textOf(entry.body.kind)];
  return done === undefined
    ? 'Intervenção resolvida'
    : `Intervenção resolvida: ${done}`;
}

const INCIDENT_ASKED: Readonly<Record<string, string>> = RESOLUTION_ASKED_TEXT;

/** O endereço de um campo como a pessoa lê; o do subcampo diz também a linha e o grupo. */
function addressText(address: string): string {
  const [group, row, sub] = address.split('/');
  if (row === undefined) {
    return group;
  }
  const line = `linha ${row} de ${group}`;
  return sub === undefined ? line : `${sub} (${line})`;
}

/** A exceção à conferência, com os campos que ela deixou passar e a justificativa; vazio sem exceção. */
function overrideDetail(override: unknown): string {
  if (!isRecord(override)) {
    return '';
  }
  const fields = Array.isArray(override.fields)
    ? override.fields.map((field) => addressText(textOf(field))).join(', ')
    : '';
  return `. Concluída sem a conferência por API em ${fields}. Justificativa: ${textOf(override.justification)}`;
}

function incidentResolutionRequestedText(entry: TimelineEntry): string {
  const asked =
    recordedClockResolution(entry.body)?.asked ??
    INCIDENT_ASKED[textOf(entry.body.kind)];
  const request =
    asked === undefined
      ? 'Resolução da intervenção pedida'
      : `Resolução da intervenção pedida: ${asked}`;
  return `${request}${overrideDetail(entry.body.override)}`;
}

const INCIDENT_REJECTIONS: Readonly<Record<string, string>> = {
  run_closed: 'a execução já estava encerrada',
  run_paused: 'a execução estava pausada',
  incident_resolved: 'a intervenção já tinha sido resolvida',
};

function incidentRejectionDetail(entry: TimelineEntry): string {
  const reason = textOf(entry.body.reason);
  if (reason === 'invalid_resolution') {
    return textOf(entry.body.message);
  }
  return INCIDENT_REJECTIONS[reason] ?? '';
}

function incidentResolutionRejectedText(entry: TimelineEntry): string {
  const detail = incidentRejectionDetail(entry);
  return detail === ''
    ? 'Resolução da intervenção recusada'
    : `Resolução da intervenção recusada: ${detail}`;
}

function childStartedText(entry: TimelineEntry): string {
  return `Etapa "${stepOf(entry)}" iniciou uma execução filha`;
}

const CHILD_CLOSINGS: Readonly<Record<string, string>> = {
  completed: 'concluída',
  cancelled: 'cancelada',
  failed: 'falhou',
};

function childClosedText(entry: TimelineEntry): string {
  const closing = CHILD_CLOSINGS[textOf(entry.body.cause)];
  return closing === undefined
    ? 'Execução filha encerrada'
    : `Execução filha ${closing}`;
}

function compensationStartedText(entry: TimelineEntry): string {
  return `Compensação da etapa "${stepOf(entry)}" iniciada`;
}

/** A tarefa que a etapa abriu; a de lista de candidatos vazia não é de ninguém até alguém indicar uma pessoa. */
function taskDispatchedText(entry: TimelineEntry): string {
  const { candidates } = entry.body;
  const step = `Etapa "${stepOf(entry)}"`;
  return Array.isArray(candidates) && candidates.length === 0
    ? `${step} sem candidato: indique quem a faz`
    : `${step} à espera de uma pessoa`;
}
type EntryText = (entry: TimelineEntry) => string;

const TEXTS: Readonly<Record<string, EntryText>> = {
  'run.started.v1': startedText,
  [START_TAKEN]: startTakenText,
  [INPUTS_RECEIVED]: inputsReceivedText,
  'task.dispatched.v1': taskDispatchedText,
  'run.step-decided.v1': decidedText,
  'card.milestone-requested.v1': (entry) =>
    `Marco "${textOf(entry.body.milestone)}" pedido ao quadro`,
  'run.milestone-settled.v1': settledText,
  'run.cancel-requested.v1': (entry) =>
    withReason('Cancelamento pedido', entry.body.reason),
  'run.pause-requested.v1': (entry) =>
    withReason('Pausa pedida', entry.body.reason),
  'run.resume-requested.v1': (entry) =>
    withReason('Retomada pedida', entry.body.reason),
  'run.migration-requested.v1': migrationRequestedText,
  'run.migration-aborted.v1': () => 'Pedido de migração desfeito',
  'card.run-swap-requested.v1': () =>
    'Troca da reserva do cartão pedida para a execução nova',
  'run.migrated.v1': migratedText,
  'run.paused.v1': () => 'Processo pausado',
  'run.resumed.v1': () => 'Processo retomado',
  'run.closed.v1': closedText,
  'run.decision-rejected.v1': rejectedText,
  'task.withdrawn.v1': withdrawnText,
  'run.timer-started.v1': timerStartedText,
  'run.timer-withdrawn.v1': timerWithdrawnText,
  'run.signal-requested.v1': signalRequestedText,
  'run.signal-wait-started.v1': signalWaitStartedText,
  'run.signal-wait-withdrawn.v1': (entry) =>
    withdrawalText('Espera do sinal retirada', entry.body.reason),
  'run.signal-rejected.v1': signalRejectedText,
  'run.incident-opened.v1': incidentOpenedText,
  'run.incident-resolution-requested.v1': incidentResolutionRequestedText,
  'run.incident-resolution-rejected.v1': incidentResolutionRejectedText,
  'run.incident-resolved.v1': incidentResolvedText,
  'run.incident-withdrawn.v1': (entry) =>
    withdrawalText('Intervenção retirada', entry.body.reason),
  'run.compensation-started.v1': compensationStartedText,
  'run.compensation-completed.v1': () => 'Compensação concluída',
  'run.child-started.v1': childStartedText,
  'run.child-closed.v1': childClosedText,
  'run.child-withdrawn.v1': (entry) =>
    withdrawalText('Espera da execução filha retirada', entry.body.reason),
  'run.activity-started.v1': activityStartedText,
  'run.activity-completed.v1': activityCompletedText,
  'run.activity-withdrawn.v1': activityWithdrawnText,
  'run.error-thrown.v1': errorThrownText,
  'run.error-caught.v1': errorCaughtText,
  'run.error-propagated.v1': errorPropagatedText,
  'run.escalation-thrown.v1': escalationThrownText,
  'run.escalation-caught.v1': escalationCaughtText,
  'run.escalation-unresolved.v1': escalationUnresolvedText,
  'run.escalation-propagated.v1': escalationPropagatedText,
  'run.signal-thrown.v1': signalThrownText,
  'run.signal-caught.v1': signalCaughtText,
  'run.boundary-triggered.v1': boundaryTriggeredText,
  'run.activity-cancelled.v1': activityCancelledText,
  'run.scope-terminated.v1': scopeTerminatedText,
  ...MESSAGE_TEXTS,
  ...AD_HOC_TEXTS,
  ...CANDIDATE_GAP_TEXTS,
  ...REPETITION_TEXTS,
  [EVENT_RACE_DECIDED]: raceDecidedText,
};

/** O fato da linha do tempo da execução em uma frase para a tela; tipo desconhecido vira o próprio nome. */
export function timelineText(entry: TimelineEntry): string {
  const text = TEXTS[entry.type];
  return text === undefined ? entry.type : text(entry);
}
