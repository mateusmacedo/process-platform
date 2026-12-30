import { requestResolution } from '../execution/incident-resolution';
import {
  allowedResolutionsOf,
  type CheckOverride,
  type ResolutionAssignee,
  type ResolutionRequest,
} from '../execution/incident-resolution-rules';
import type {
  FieldRecord,
  IncidentRecord,
  JsonObject,
  ResolutionKind,
} from '../execution/records';
import { repetitionView } from '../execution/repetition-views';
import { requirePermission } from '../execution/task-rules';
import type { ExecutionWorld } from '../execution/world';
import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';

const OK = 200;
const ACCEPTED = 202;
const BAD_REQUEST = 400;
const OPEN_STATE = 'open';
const OVERRIDE_CHECKS = 'executions:override-check';
const KINDS: readonly ResolutionKind[] = [
  'retry',
  'skip',
  'confirm',
  'reassign',
  'fail',
];

type IncidentRequest = ServiceRequest<ExecutionWorld>;

/** O campo no formato do `StepField`: `options` só quando há opções, e `itemType` só na lista de valores. */
function fieldView(field: FieldRecord): JsonObject {
  const { options, ...rest } = field;
  return options.length === 0
    ? { ...rest }
    : { ...rest, options: [...options] };
}

/**
 * O incidente no formato do `IncidentResponse` do `run`: o formulário da tarefa vencida (`resolution`, `choices`,
 * `fields` e `initialValues`), no incidente de marco só o que ele tem (sem `resolution`, com `milestone`) e o motivo da
 * atividade em `detail`, `null` nas outras origens, como o serviço o serializa.
 */
function incidentView(incident: IncidentRecord): JsonObject {
  return {
    incidentId: incident.incidentId,
    runId: incident.runId,
    activationId: incident.activationId,
    step: incident.step,
    stepName: incident.stepName,
    cause: incident.cause,
    state: incident.state,
    openedAt: incident.openedAt,
    allowedResolutions: [...allowedResolutionsOf(incident)],
    milestone: incident.milestone,
    ...(incident.resolution === null
      ? {}
      : { resolution: incident.resolution }),
    choices: incident.choices.map((choice) => ({ ...choice })),
    fields: incident.fields.map(fieldView),
    initialValues: { ...incident.initialValues },
    cardId: incident.cardId,
    boardId: incident.boardId,
    processId: incident.processId,
    processVersion: incident.processVersion,
    processName: incident.processName,
    detail: incident.detail === null ? null : { ...incident.detail },
    ...repetitionView(incident),
  };
}

function invalidState(): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message: 'O estado do incidente só pode ser open.',
  });
}

/**
 * Os incidentes abertos do workspace, do aberto há mais tempo para o mais novo, numa página só: o e2e não tem incidentes
 * que passem do tamanho da página do serviço. Outro estado que não `open` é recusado, como o índice do serviço.
 */
function listIncidents({ world, query }: IncidentRequest): ServiceAnswer {
  const state = query.get('state');
  if (state !== null && state !== OPEN_STATE) {
    invalidState();
  }
  const items = world.incidents
    .filter((incident) => incident.state === OPEN_STATE)
    .map(incidentView);
  return { status: OK, body: { items, nextCursor: null } };
}

function textOrNull(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function assigneeOf(value: unknown): ResolutionAssignee | null {
  if (typeof value !== 'object' || value === null) {
    return null;
  }
  const { kind, id } = value as JsonObject;
  const known = kind === 'person' || kind === 'role' || kind === 'anyone';
  return known ? { kind, id: textOrNull(id) } : null;
}

function overrideOf(value: unknown): CheckOverride | null {
  if (typeof value !== 'object' || value === null) {
    return null;
  }
  return { justification: String((value as JsonObject).justification) };
}

/** Lê o corpo do pedido; o contrato já conferiu o formato. */
function resolutionRequestOf(body: unknown): ResolutionRequest {
  const asked = (body ?? {}) as JsonObject;
  const values =
    typeof asked.values === 'object' && asked.values !== null
      ? (asked.values as JsonObject)
      : null;
  return {
    kind: KINDS.find((kind) => kind === asked.kind) ?? 'retry',
    exit: textOrNull(asked.exit),
    values,
    assignee: assigneeOf(asked.assignee),
    note: textOrNull(asked.note),
    override: overrideOf(asked.override),
  };
}

/** A resolução pedida: `202` com o recibo; as recusas do contrato saem do motor simulado. */
function resolveIncident({
  world,
  params,
  body,
}: IncidentRequest): ServiceAnswer {
  const request = resolutionRequestOf(body);
  if (request.override) {
    requirePermission(world.caller, OVERRIDE_CHECKS);
  }
  const receipt = requestResolution({
    world,
    runId: params.runId,
    incidentId: params.incidentId,
    request,
  });
  return { status: ACCEPTED, body: receipt };
}

/** Os handlers dos incidentes, pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export const INCIDENT_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'get /incidents': listIncidents,
  'post /runs/{runId}/incidents/{incidentId}/resolutions': resolveIncident,
};
