import type { CollectionItem } from '@/shared/process/collection-item';
import type { StepStates } from '@/shared/process/step-marks';
import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  isTimestamp,
  knownOption,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';
import { toCollectionItem } from './collection-item-contract';
import { type RunProcessData, toRunProcessData } from './run-data-contract';
import { toRunStepStates } from './run-steps-contract';

/** O ciclo de vida da execução: ativa, pausada, em cancelamento ou encerrada. */
export type RunLifecycle = 'active' | 'paused' | 'cancelling' | 'closed';

export const RUN_LIFECYCLES: readonly RunLifecycle[] = [
  'active',
  'paused',
  'cancelling',
  'closed',
];

/**
 * O que a etapa em curso espera: uma pessoa (pela tarefa), o quadro aplicar um marco, o vencimento de um temporizador,
 * um sinal, uma pessoa resolver um incidente, a execução filha acabar ou a atividade automática terminar.
 */
export type ActivationWaiting =
  | 'person'
  | 'milestone'
  | 'time'
  | 'signal'
  | 'incident'
  | 'child'
  | 'activity';

const WAITINGS: readonly ActivationWaiting[] = [
  'person',
  'milestone',
  'time',
  'signal',
  'incident',
  'child',
  'activity',
];

/** Como a execução começou: pela coluna de início do vínculo ou à mão, no cartão. */
export type RunTrigger = 'column' | 'manual' | 'automation';

const TRIGGERS: readonly RunTrigger[] = ['column', 'manual', 'automation'];

/** O pedido de uma pessoa que o motor ainda não confirmou. */
export type PendingKind = 'cancel' | 'pause' | 'resume';

const PENDING_KINDS: readonly PendingKind[] = ['cancel', 'pause', 'resume'];

/** Por que a execução acabou: chegou ao fim, foi cancelada, falhou ou foi migrada para outra execução. */
export type ClosingCause = 'completed' | 'cancelled' | 'failed' | 'migrated';

const CLOSING_CAUSES: readonly ClosingCause[] = [
  'completed',
  'cancelled',
  'failed',
  'migrated',
];

export type OutcomeKind =
  | 'completed'
  | 'rejected'
  | 'cancelled'
  | 'expired'
  | 'other';

const OUTCOME_KINDS: readonly OutcomeKind[] = [
  'completed',
  'rejected',
  'cancelled',
  'expired',
  'other',
];

/** Uma etapa em curso da execução; a que espera pessoa traz a tarefa. */
export interface RunActivation {
  /** O identificador da ativação, que o pedido de sinal usa para dizer qual etapa recebe; vazio quando o serviço não o enviou. */
  readonly activationId: string;
  /** No formato `<runId>.<activationId>`; `null` na etapa que não espera pessoa (marco, temporizador, sinal). */
  readonly taskId: string | null;
  /** O endereço da etapa no desenho, com os subprocessos separados por `/`. */
  readonly step: string;
  readonly stepName: string;
  readonly waiting: ActivationWaiting;
  readonly milestone: string | null;
  /** O vencimento da espera (ISO 8601), como o do temporizador ou o prazo do sinal; sem ele, a espera não tem vencimento conhecido. */
  readonly dueAt?: string;
  /** O evento que a etapa de sinal espera; sem ele, o nó não define o evento e quem registra o sinal o informa. */
  readonly eventName?: string;
  /** O item do "para cada" que a etapa resolve; sem ele, a etapa não é de um item. */
  readonly item?: CollectionItem;
  /** O incidente que a etapa `incident` espera resolver; sem ele, a etapa não é de um incidente. */
  readonly incidentId?: string;
  /** A execução filha que a etapa `child` espera terminar; sem ela, a etapa não é de uma filha. */
  readonly childRunId?: string;
  /** O título da atividade que a etapa `activity` executa; sem ele, a etapa não diz qual atividade é. */
  readonly activityTitle?: string;
  /** O endereço da etapa concluída que esta ativação desfaz (compensação); sem ele, a ativação não é de uma compensação. */
  readonly compensationOf?: string;
}

export interface RunPending {
  readonly kind: PendingKind;
  readonly requestedBy: string;
  readonly reason: string | null;
  readonly requestedAt: string;
}

/** O desfecho nomeado do Fim que encerrou a execução. */
export interface RunOutcome {
  readonly kind: OutcomeKind;
  readonly label: string;
}

export interface RunClosing {
  readonly cause: ClosingCause;
  readonly outcome: RunOutcome | null;
  readonly reason: string | null;
  readonly closedAt: string;
}

/** A execução como o serviço `run` a devolve: ciclo de vida, etapas em curso, pedido pendente, encerramento e versão. */
export interface RunData {
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly processName: string | null;
  readonly bindingKey: string;
  readonly bindingVersion: number;
  readonly milestones: readonly string[];
  readonly trigger: RunTrigger;
  readonly startedBy: string;
  readonly startedAt: string;
  readonly lifecycle: RunLifecycle;
  readonly activations: readonly RunActivation[];
  /** O estado de cada etapa depois do último passo, para o diagrama; `null` antes do primeiro passo e nas execuções antigas. */
  readonly stepStates: StepStates | null;
  /** O que cada etapa deixou para as seguintes; `null` antes do primeiro passo e nas execuções antigas. */
  readonly data: RunProcessData | null;
  readonly pending: RunPending | null;
  readonly closing: RunClosing | null;
  /** A execução mãe, quando esta é uma execução filha de um subprocesso; `null` na execução que não é filha. */
  readonly parentRunId: string | null;
  /** A etapa da mãe (`activationId`) que originou esta filha; `null` na execução que não é filha. */
  readonly parentActivationId: string | null;
  /** A execução de origem, quando esta foi criada por uma migração; `null` na execução que não veio de migração. */
  readonly migratedFrom?: string | null;
  /** A execução que recebeu o trabalho desta, quando ela foi migrada; `null` enquanto não foi migrada. */
  readonly migratedTo?: string | null;
}

/** Um fato da linha do tempo da execução, como o serviço o gravou. */
export interface TimelineEntry {
  readonly eventId: string;
  /** O tipo do fato, como `run.step-decided.v1`. */
  readonly type: string;
  readonly occurredAt: string;
  readonly actor: string;
  readonly body: UnknownRecord;
}

function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function textOrEmpty(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function toActivation(value: unknown): RunActivation | null {
  if (!isRecord(value) || !isFilledText(value.step)) {
    return null;
  }
  const waiting = knownOption({ value: value.waiting, options: WAITINGS });
  if (waiting === undefined) {
    return null;
  }
  return {
    activationId: textOrEmpty(value.activationId),
    taskId: textOrNull(value.taskId),
    step: value.step,
    stepName: isFilledText(value.stepName) ? value.stepName : value.step,
    waiting,
    milestone: textOrNull(value.milestone),
    dueAt: isTimestamp(value.dueAt) ? value.dueAt : undefined,
    eventName: optionalText(value.eventName),
    item: toCollectionItem(value.item) ?? undefined,
    incidentId: optionalText(value.incidentId),
    childRunId: optionalText(value.childRunId),
    activityTitle: optionalText(value.activityTitle),
    compensationOf: optionalText(value.compensationOf),
  };
}

function toPending(value: unknown): RunPending | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: PENDING_KINDS });
  if (kind === undefined) {
    return null;
  }
  return {
    kind,
    requestedBy: textOrEmpty(value.requestedBy),
    reason: textOrNull(value.reason),
    requestedAt: textOrEmpty(value.requestedAt),
  };
}

function toOutcome(value: unknown): RunOutcome | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: OUTCOME_KINDS });
  if (kind === undefined) {
    return null;
  }
  return { kind, label: textOrEmpty(value.label) };
}

function toClosing(value: unknown): RunClosing | null {
  if (!isRecord(value)) {
    return null;
  }
  const cause = knownOption({ value: value.cause, options: CLOSING_CAUSES });
  if (cause === undefined) {
    return null;
  }
  return {
    cause,
    outcome: toOutcome(value.outcome),
    reason: textOrNull(value.reason),
    closedAt: textOrEmpty(value.closedAt),
  };
}

interface RunIdentity {
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
}

function identityOf(value: UnknownRecord): RunIdentity | null {
  const { runId, cardId, boardId, processId, processVersion } = value;
  if (
    !isFilledText(runId) ||
    !isFilledText(cardId) ||
    !isFilledText(boardId) ||
    !isFilledText(processId) ||
    !isPositiveInteger(processVersion)
  ) {
    return null;
  }
  return { runId, cardId, boardId, processId, processVersion };
}

interface RunState {
  readonly lifecycle: RunLifecycle;
  readonly trigger: RunTrigger;
  readonly activations: readonly RunActivation[];
  readonly milestones: readonly string[];
}

function stateOf(value: UnknownRecord): RunState | null {
  const lifecycle = knownOption({
    value: value.lifecycle,
    options: RUN_LIFECYCLES,
  });
  const trigger = knownOption({ value: value.trigger, options: TRIGGERS });
  const activations = listOf(value.activations ?? [], toActivation);
  const milestones = listOf(value.milestones ?? [], textOrNull);
  if (
    lifecycle === undefined ||
    trigger === undefined ||
    activations === null ||
    milestones === null
  ) {
    return null;
  }
  return { lifecycle, trigger, activations, milestones };
}

/** O recibo que o serviço devolve ao aceitar um sinal: a ativação, o evento e quando o pedido foi recebido. */
export interface SignalReceipt {
  readonly activationId: string;
  readonly eventName: string;
  readonly receivedAt: string;
}

/** Lê o recibo do sinal; `null` quando ele sai do formato. */
export function toSignalReceipt(value: unknown): SignalReceipt | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.activationId) ||
    !isFilledText(value.eventName)
  ) {
    return null;
  }
  return {
    activationId: value.activationId,
    eventName: value.eventName,
    receivedAt: textOrEmpty(value.receivedAt),
  };
}

/** Lê uma execução do contrato do `run`; `null` quando ela sai do formato. */
export function toRun(value: unknown): RunData | null {
  if (!isRecord(value)) {
    return null;
  }
  const identity = identityOf(value);
  const state = stateOf(value);
  if (identity === null || state === null) {
    return null;
  }
  return {
    ...identity,
    ...state,
    processName: textOrNull(value.processName),
    bindingKey: textOrEmpty(value.bindingKey),
    bindingVersion: isPositiveInteger(value.bindingVersion)
      ? value.bindingVersion
      : 0,
    startedBy: textOrEmpty(value.startedBy),
    startedAt: textOrEmpty(value.startedAt),
    stepStates: toRunStepStates(value.stepStates),
    data: toRunProcessData(value.data),
    pending: toPending(value.pending),
    closing: toClosing(value.closing),
    parentRunId: textOrNull(value.parentRunId),
    parentActivationId: textOrNull(value.parentActivationId),
    migratedFrom: textOrNull(value.migratedFrom),
    migratedTo: textOrNull(value.migratedTo),
  };
}

/** Lê uma página de execuções; `null` quando alguma sai do formato. */
export function toRunPage(value: unknown): Page<RunData> | null {
  return toPage({ value, read: toRun });
}

function toTimelineEntry(value: unknown): TimelineEntry | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.eventId) ||
    !isFilledText(value.type)
  ) {
    return null;
  }
  return {
    eventId: value.eventId,
    type: value.type,
    occurredAt: textOrEmpty(value.occurredAt),
    actor: textOrEmpty(value.actor),
    body: isRecord(value.body) ? value.body : {},
  };
}

/** Lê uma página da linha do tempo, do fato mais recente ao mais antigo; `null` quando algum sai do formato. */
export function toTimelinePage(value: unknown): Page<TimelineEntry> | null {
  return toPage({ value, read: toTimelineEntry });
}
