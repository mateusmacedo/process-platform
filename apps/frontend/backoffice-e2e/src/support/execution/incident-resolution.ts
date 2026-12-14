import { retryCapacityWait } from '../board-service/capacity-waits';
import { ServiceRefusal } from '../service-refusal';
import {
  comesFromActivity,
  confirmActivity,
  retryActivity,
} from './activity-ends';
import { keepCompensable } from './cancellation';
import { openChild } from './child-opening';
import { reopenTask } from './incidents';
import type {
  ActivationRecord,
  AssigneeRecord,
  IncidentCause,
  IncidentRecord,
  JsonObject,
  ResolutionKind,
  RunRecord,
} from './records';
import { enterStop } from './run-flow';
import { keepDecidedData } from './step-data';
import type { RunAt } from './task-opening';
import { leaveActivation, resolveWait } from './waits';
import type { ExecutionWorld } from './world';

const BAD_REQUEST = 400;
const CONFLICT = 409;
const UNPROCESSABLE = 422;
const COMPLETED_EXIT = 'out';
const SYSTEM_ACTOR = 'system';

const ALLOWED_BY_CAUSE: Readonly<
  Record<IncidentCause, readonly ResolutionKind[]>
> = {
  'task-expired': ['retry', 'skip', 'confirm', 'reassign'],
  'capacity-expired': ['retry', 'skip'],
  'child-failed': ['retry', 'skip', 'confirm'],
  'activity-failed': ['retry', 'skip', 'confirm'],
  'uncertain-effect': ['confirm', 'retry'],
};

/** O responsável que a reatribuição pede: `anyone` sem `id`, pessoa e papel com `id`. */
export interface ResolutionAssignee {
  readonly kind: 'person' | 'role' | 'anyone';
  readonly id?: string | null;
}

/** O pedido de resolução, no formato do `ResolutionBody` do `run`. */
export interface ResolutionRequest {
  readonly kind: ResolutionKind;
  readonly exit?: string | null;
  readonly values?: JsonObject | null;
  readonly assignee?: ResolutionAssignee | null;
  readonly note?: string | null;
}

/** O recibo da resolução, como o `run` o devolve com `202`: o pedido gravado, a caminho do motor. */
export interface ResolutionReceipt {
  readonly incidentId: string;
  readonly kind: ResolutionKind;
  readonly requestedAt: string;
}

/** As resoluções que o serviço aceita agora: as da causa, enquanto o incidente espera; nenhuma depois. */
export function allowedResolutionsOf(
  incident: IncidentRecord,
): readonly ResolutionKind[] {
  return incident.state === 'open' ? ALLOWED_BY_CAUSE[incident.cause] : [];
}

interface Refusal {
  readonly status: number;
  readonly code: string;
  readonly message: string;
}

function refuse({ status, code, message }: Refusal): never {
  throw new ServiceRefusal({ status, code, message });
}

function invalidInput(message: string): never {
  refuse({ status: BAD_REQUEST, code: 'invalid_input', message });
}

/** A execução encerrada, em cancelamento, pausada ou com a pausa pedida não recebe resolução. */
function requireRunAccepts(run: RunRecord): void {
  if (run.lifecycle === 'closed') {
    refuse({
      status: CONFLICT,
      code: 'run_closed',
      message: 'A execução já foi encerrada.',
    });
  }
  if (run.lifecycle === 'cancelling') {
    refuse({
      status: CONFLICT,
      code: 'run_closed',
      message: 'A execução está sendo cancelada.',
    });
  }
  if (run.lifecycle === 'paused' || run.pending?.kind === 'pause') {
    refuse({
      status: CONFLICT,
      code: 'run_paused',
      message: 'A execução está pausada.',
    });
  }
}

/**
 * O que a API confere sem o desenho: o `skip` e o `confirm` da etapa que escolhe pedem uma das saídas, as outras
 * resoluções não levam saída, só o `confirm` leva valores e só o `reassign` leva responsável.
 */
function requireFits(incident: IncidentRecord, request: ResolutionRequest) {
  const { kind, exit } = request;
  const chooses =
    (kind === 'skip' || kind === 'confirm') && incident.choices.length > 0;
  const hasExit = exit !== undefined && exit !== null;
  if (chooses && !hasExit) {
    invalidInput('Escolha a saída da etapa.');
  }
  if (chooses && !incident.choices.some((choice) => choice.id === exit)) {
    invalidInput('A etapa não tem essa saída.');
  }
  if (!chooses && hasExit) {
    invalidInput('Essa resolução não escolhe saída.');
  }
  const hasValues = Object.keys(request.values ?? {}).length > 0;
  if (kind !== 'confirm' && hasValues) {
    invalidInput('Só a confirmação leva valores.');
  }
  if (kind !== 'reassign' && request.assignee) {
    invalidInput('Só a reatribuição leva responsável.');
  }
}

interface Applying extends RunAt {
  readonly incident: IncidentRecord;
  readonly request: ResolutionRequest;
}

function assigneeOf(
  assignee: ResolutionAssignee | null | undefined,
): AssigneeRecord {
  if (assignee?.kind === 'person' || assignee?.kind === 'role') {
    return { kind: assignee.kind, id: assignee.id ?? '' };
  }
  return { kind: 'anyone', id: null };
}

function activationOf(
  run: RunRecord,
  incident: IncidentRecord,
): ActivationRecord {
  const found = run.activations.find(
    (candidate) => candidate.activationId === incident.activationId,
  );
  if (found === undefined) {
    throw new Error(
      `A execução ${run.runId} não tem a ativação do incidente ${incident.incidentId}.`,
    );
  }
  return found;
}

/**
 * `retry` do incidente de marco: o `board` recebe o pedido de novo, a espera volta ao fim da fila com prazo novo, e a
 * etapa espera o marco numa ativação nova.
 */
function retryMilestone({ world, run, incident }: Applying): void {
  const card = world.board.cards.find(
    (candidate) => candidate.id === run.cardId,
  );
  if (card === undefined) {
    throw new Error(`O card ${run.cardId} não existe no quadro simulado.`);
  }
  retryCapacityWait({ world: world.board, card });
  const activationId = `activation-${world.nextNumber()}`;
  world.record({
    run,
    type: 'card.milestone-requested.v1',
    body: {
      activationId,
      milestone: incident.milestone,
      step: incident.step,
    },
  });
  const current = world.run(run.runId);
  world.saveRun({
    ...current,
    activations: current.activations.map((candidate) =>
      candidate.activationId === incident.activationId
        ? {
            activationId,
            taskId: null,
            step: incident.step,
            stepName: incident.stepName,
            waiting: 'milestone',
            milestone: incident.milestone,
          }
        : candidate,
    ),
  });
}

/** `retry` da filha que falhou: a etapa abre outra execução filha, a partir do começo do processo chamado. */
function retryChild({ world, run, incident }: Applying): void {
  const opened = openChild({
    world,
    run,
    scripted: { step: incident.step, wait: { kind: 'child' } },
  });
  const current = world.run(run.runId);
  world.saveRun({
    ...current,
    activations: current.activations.map((candidate) =>
      candidate.activationId === incident.activationId ? opened : candidate,
    ),
  });
  if (opened.childRunId !== undefined) {
    enterStop({ world, run: world.run(opened.childRunId), stop: 0 });
  }
}

/**
 * `retry` e `reassign`: a tarefa vencida abre de novo, o marco é pedido de novo, a filha que falhou recomeça e a
 * atividade é chamada de novo.
 */
function reopen(applying: Applying): void {
  const { world, run, incident, request } = applying;
  if (incident.cause === 'child-failed') {
    retryChild(applying);
    return;
  }
  if (comesFromActivity(incident.cause)) {
    retryActivity(applying);
    return;
  }
  if (incident.taskId === null) {
    retryMilestone(applying);
    return;
  }
  const task = world.task(incident.taskId);
  reopenTask({
    world,
    run,
    activationId: incident.activationId,
    task,
    assignee:
      request.kind === 'reassign'
        ? assigneeOf(request.assignee)
        : task.assignee,
  });
}

/**
 * `skip` e `confirm`: a etapa segue sem esperar a pessoa, pela saída escolhida (ou pela única da etapa); o `confirm` da
 * tarefa vencida e o da atividade gravam os valores como dados da etapa. No marco, a etapa só sai.
 */
function follow(applying: Applying): void {
  const { world, run, incident, request } = applying;
  const activation = activationOf(run, incident);
  if (incident.cause === 'capacity-expired') {
    leaveActivation({ world, run, activationId: activation.activationId });
    return;
  }
  if (request.kind === 'confirm' && comesFromActivity(incident.cause)) {
    confirmActivity({
      world,
      run,
      incident,
      values: { ...request.values },
      note: request.note ?? null,
    });
    return;
  }
  const task =
    incident.taskId === null ? undefined : world.task(incident.taskId);
  const withData =
    request.kind === 'confirm' && task !== undefined
      ? keepDecidedData({
          world,
          run,
          task,
          asked: {
            action: task.resolution,
            exits: request.exit ? [request.exit] : [],
            values: { ...request.values },
            note: request.note ?? null,
          },
        })
      : run;
  const concluded =
    request.kind === 'confirm' && task !== undefined
      ? keepCompensable({ world, run: withData, task })
      : withData;
  resolveWait({
    world,
    run: concluded,
    activation,
    exits: [request.exit ?? COMPLETED_EXIT],
  });
}

/** O motor aplica a resolução: o incidente sai do agregado (`run.incident-resolved.v1`) e a etapa reage ao tipo. */
function applyResolution(applying: Applying): void {
  const { world, run, incident, request } = applying;
  world.record({
    run,
    type: 'run.incident-resolved.v1',
    body: {
      runId: run.runId,
      incidentId: incident.incidentId,
      activationId: incident.activationId,
      kind: request.kind,
    },
    actor: SYSTEM_ACTOR,
  });
  if (request.kind === 'retry' || request.kind === 'reassign') {
    reopen(applying);
    return;
  }
  follow({ ...applying, run: world.run(run.runId) });
}

export interface ResolutionOrder {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly incidentId: string;
  readonly request: ResolutionRequest;
}

function requestedBody(
  incident: IncidentRecord,
  request: ResolutionRequest,
): JsonObject {
  return {
    runId: incident.runId,
    incidentId: incident.incidentId,
    activationId: incident.activationId,
    kind: request.kind,
    ...(request.exit ? { exit: request.exit } : {}),
    values: { ...request.values },
    ...(request.assignee ? { assignee: { ...request.assignee } } : {}),
    ...(request.note ? { note: request.note } : {}),
  };
}

/**
 * A resolução pedida por uma pessoa, como o `run` a aceita, na ordem dele: a execução encerrada ou em cancelamento
 * (`run_closed`), pausada ou com a pausa pedida (`run_paused`), o incidente que não existe (`404`), o já resolvido
 * (`incident_resolved`), a resolução que a causa não permite (`resolution_not_allowed`) e o que não cabe no incidente
 * (`invalid_input`). Aceita, o pedido fica na linha do tempo e o motor simulado o aplica na hora.
 */
export function requestResolution(order: ResolutionOrder): ResolutionReceipt {
  const { world, runId, incidentId, request } = order;
  const run = world.run(runId);
  requireRunAccepts(run);
  const incident = world.incident({ runId, incidentId });
  if (incident.state !== 'open') {
    refuse({
      status: CONFLICT,
      code: 'incident_resolved',
      message: 'O incidente já foi resolvido.',
    });
  }
  if (!allowedResolutionsOf(incident).includes(request.kind)) {
    refuse({
      status: UNPROCESSABLE,
      code: 'resolution_not_allowed',
      message: 'O incidente não aceita essa resolução.',
    });
  }
  requireFits(incident, request);
  world.record({
    run,
    type: 'run.incident-resolution-requested.v1',
    body: requestedBody(incident, request),
  });
  world.saveIncident({ ...incident, state: 'resolved' });
  applyResolution({ world, run: world.run(runId), incident, request });
  return {
    incidentId,
    kind: request.kind,
    requestedAt: new Date().toISOString(),
  };
}
