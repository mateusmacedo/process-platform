import type { FieldValues } from '@/shared/process/fields';
import type { StepInstance } from '@/shared/process/step-instance';
import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';
import { toFieldValues } from './field-values-contract';
import { toStepInstance } from './step-instance-contract';
import type { TaskField, TaskOption } from './task-contract';
import {
  toField as toTaskField,
  toOption as toTaskOption,
} from './task-contract-readers';

/**
 * Por que a etapa parou: a tarefa venceu, a espera por vaga venceu, a execução filha falhou ou foi cancelada, a atividade
 * automática falhou sem repetição, não se sabe se o efeito dela aconteceu, nenhuma borda capturou o erro, o ciclo passou do
 * máximo de voltas ou a origem da etapa que se repete não se calculou. Nas duas da borda a etapa segue: a repetição do
 * evento não se calcula (`timer-not-evaluated`) ou parou porque o histórico da execução encheu (`history-limit`).
 */
export type IncidentCause =
  | 'task-expired'
  | 'capacity-expired'
  | 'child-failed'
  | 'activity-failed'
  | 'uncertain-effect'
  | 'unhandled-error'
  | 'cycle-limit'
  | 'timer-not-evaluated'
  | 'history-limit'
  | 'repetition-input';

const CAUSES: readonly IncidentCause[] = [
  'task-expired',
  'capacity-expired',
  'child-failed',
  'activity-failed',
  'uncertain-effect',
  'unhandled-error',
  'cycle-limit',
  'timer-not-evaluated',
  'history-limit',
  'repetition-input',
];

/** O incidente espera uma pessoa (`open`), já foi resolvido (`resolved`) ou foi retirado com a etapa (`closed`). */
export type IncidentState = 'open' | 'resolved' | 'closed';

const STATES: readonly IncidentState[] = ['open', 'resolved', 'closed'];

/** O que uma pessoa faz com a etapa parada: repetir, pular, confirmar o resultado ou reatribuir a tarefa. */
export type IncidentResolutionKind =
  | 'retry'
  | 'skip'
  | 'confirm'
  | 'reassign'
  | 'fail';

const RESOLUTION_KINDS: readonly IncidentResolutionKind[] = [
  'retry',
  'skip',
  'confirm',
  'reassign',
  'fail',
];

/**
 * O motivo da falha da atividade, como o worker o detalha: um código estável e uma mensagem feita para a tela. Cada parte
 * pode faltar.
 */
export interface IncidentDetail {
  readonly code?: string;
  readonly message?: string;
}

/**
 * A etapa que parou e espera uma pessoa resolver, como o serviço `run` a devolve (a tela se chama "Intervenções").
 *
 * NOTE: `choices`, `fields` e `initialValues` são os do formulário da tarefa (`TaskResponse` do `task`) e vêm sempre,
 * vazios no incidente de marco; a etapa que escolhe pede uma das `choices` como `exit` no `skip` e no `confirm`.
 */
export interface IncidentData {
  readonly incidentId: string;
  readonly runId: string;
  /** A ativação que parou; no `run`, vira `activations[].activationId` da ativação `incident`. */
  readonly activationId: string;
  readonly step: string;
  readonly stepName: string;
  readonly cause: IncidentCause;
  /** O motivo que o serviço dá, nas causas que têm um; sem ele, a tela diz só a causa. */
  readonly detail?: IncidentDetail;
  readonly state: IncidentState;
  /** Desde quando a etapa espera (ISO 8601). */
  readonly openedAt: string;
  /** As resoluções que o serviço aceita agora; o que o painel não conhece não entra. */
  readonly allowedResolutions: readonly IncidentResolutionKind[];
  /** As saídas da etapa que escolhe, para o `skip` e o `confirm`; vazio na etapa que conclui e no marco. */
  readonly choices: readonly TaskOption[];
  /** Os campos que o `confirm` pede, no formato do formulário da tarefa; vazio sem campos. */
  readonly fields: readonly TaskField[];
  /** Os valores com que os campos do `confirm` começam, calculados pelo processo, pelo id do campo. */
  readonly initialValues: FieldValues;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  /** A instância que parou, na etapa que se repete; sem ela, o incidente é da etapa inteira. */
  readonly repetition?: StepInstance;
}

/**
 * A chave que identifica um incidente na lista do espaço: o serviço numera os incidentes por execução
 * (`incident-<n>`), então o `incidentId` sozinho se repete entre execuções.
 */
export function incidentKeyOf(
  incident: Pick<IncidentData, 'runId' | 'incidentId'>,
): string {
  return `${incident.runId}/${incident.incidentId}`;
}

/** O recibo do pedido de resolução: o serviço o aceitou (`202`) e o processo o aplica depois. */
export interface ResolutionReceipt {
  readonly incidentId: string;
  /** Quando o pedido foi gravado (ISO 8601); vazio sem o dado. */
  readonly requestedAt: string;
}

function textOrEmpty(value: unknown): string {
  return isFilledText(value) ? value : '';
}

/**
 * WHY: a resolução que o painel não conhece (uma nova, de um serviço mais novo) sai da lista em vez de recusar a
 * página inteira; a tela só oferece o que sabe fazer.
 */
function knownResolutions(value: unknown): readonly IncidentResolutionKind[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const kinds: IncidentResolutionKind[] = [];
  for (const entry of value) {
    const kind = knownOption({ value: entry, options: RESOLUTION_KINDS });
    if (kind !== undefined && !kinds.includes(kind)) {
      kinds.push(kind);
    }
  }
  return kinds;
}

interface IncidentIdentity {
  readonly incidentId: string;
  readonly runId: string;
  readonly activationId: string;
  readonly step: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
}

function identityOf(value: UnknownRecord): IncidentIdentity | null {
  const {
    incidentId,
    runId,
    activationId,
    step,
    cardId,
    boardId,
    processId,
    processVersion,
  } = value;
  if (
    !isFilledText(incidentId) ||
    !isFilledText(runId) ||
    !isFilledText(step) ||
    !isFilledText(cardId) ||
    !isFilledText(boardId) ||
    !isFilledText(processId) ||
    !isPositiveInteger(processVersion)
  ) {
    return null;
  }
  return {
    incidentId,
    runId,
    activationId: textOrEmpty(activationId),
    step,
    cardId,
    boardId,
    processId,
    processVersion,
  };
}

function toDetail(value: unknown): IncidentDetail | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const code = optionalText(value.code);
  const message = optionalText(value.message);
  if (code === undefined && message === undefined) {
    return undefined;
  }
  return { code, message };
}

/** Lê um incidente do contrato do `run`; `null` quando ele sai do formato. */
export function toIncident(value: unknown): IncidentData | null {
  if (!isRecord(value)) {
    return null;
  }
  const identity = identityOf(value);
  const cause = knownOption({ value: value.cause, options: CAUSES });
  const state = knownOption({ value: value.state, options: STATES });
  const choices = listOf(value.choices ?? [], toTaskOption);
  const fields = listOf(value.fields ?? [], toTaskField);
  if (
    identity === null ||
    cause === undefined ||
    state === undefined ||
    choices === null ||
    fields === null
  ) {
    return null;
  }
  return {
    ...identity,
    stepName: isFilledText(value.stepName) ? value.stepName : identity.step,
    cause,
    detail: toDetail(value.detail),
    state,
    openedAt: textOrEmpty(value.openedAt),
    allowedResolutions: knownResolutions(value.allowedResolutions),
    choices,
    fields,
    initialValues: toFieldValues(value.initialValues),
    repetition: toStepInstance(value.repetition),
  };
}

/** Lê uma página de incidentes; `null` quando algum sai do formato. */
export function toIncidentPage(value: unknown): Page<IncidentData> | null {
  return toPage({ value, read: toIncident });
}

/** Lê o recibo da resolução; o corpo vazio vale como recibo sem dados, e o que não é objeto sai do formato. */
export function toResolutionReceipt(value: unknown): ResolutionReceipt | null {
  if (value === undefined || value === null) {
    return { incidentId: '', requestedAt: '' };
  }
  if (!isRecord(value)) {
    return null;
  }
  return {
    incidentId: textOrEmpty(value.incidentId),
    requestedAt: textOrEmpty(value.requestedAt),
  };
}
