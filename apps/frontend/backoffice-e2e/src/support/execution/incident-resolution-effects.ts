import { retryCapacityWait } from '../board-service/capacity-waits';
import {
  comesFromActivity,
  confirmActivity,
  retryActivity,
} from './activity-ends';
import { keepCompensable } from './cancellation';
import { openChild } from './child-opening';
import { shownValuesOf } from './field-visibility';
import type {
  ResolutionAssignee,
  ResolutionRequest,
} from './incident-resolution-rules';
import { type IncidentForm, openIncident, reopenTask } from './incidents';
import type {
  ActivationRecord,
  AssigneeRecord,
  IncidentDetailRecord,
  IncidentRecord,
  RunRecord,
} from './records';
import { retryRepetition } from './repetition-opening';
import { enterStop } from './run-flow';
import { keepDecidedData } from './step-data';
import type { RunAt } from './task-opening';
import { leaveActivation, resolveWait } from './waits';

const COMPLETED_EXIT = 'out';

const SYSTEM_ACTOR = 'system';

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
 * atividade é chamada de novo, o ciclo parado segue da Convergência e a origem da repetição é calculada de novo.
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
  if (incident.cause === 'cycle-limit') {
    const { activationId } = incident;
    leaveActivation({ world, run: world.run(run.runId), activationId });
    return;
  }
  if (incident.cause === 'repetition-input') {
    retryRepetition(applying);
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
  const values = shownValuesOf({
    fields: incident.fields,
    values: request.values ?? {},
  });
  if (incident.cause === 'capacity-expired') {
    leaveActivation({ world, run, activationId: activation.activationId });
    return;
  }
  if (request.kind === 'confirm' && comesFromActivity(incident.cause)) {
    confirmActivity({
      world,
      run,
      incident,
      values,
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
            values,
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

/** A falha que a pessoa registra no efeito incerto sem borda que a capture, como o `run` a grava. */
const REGISTERED_FAILURE: IncidentDetailRecord = {
  code: 'effect_uncertain',
  message: 'O efeito da atividade ficou incerto e foi registrado como falha.',
};

/** O formulário que o incidente levava; o que nasceu sem formulário segue sem ele. */
function formOf(incident: IncidentRecord): IncidentForm | undefined {
  const { resolution, choices, fields, initialValues } = incident;
  if (resolution === null) {
    return undefined;
  }
  return { resolution, choices, fields, initialValues };
}

/** `fail`: sem captura, a mesma ativação passa a esperar o incidente da atividade que falhou. */
function registerFailure({ world, run, incident }: Applying): void {
  openIncident({
    world,
    run,
    activation: activationOf(run, incident),
    cause: 'activity-failed',
    detail: REGISTERED_FAILURE,
    form: formOf(incident),
  });
}

/** O motor aplica a resolução: o incidente sai do agregado (`run.incident-resolved.v1`) e a etapa reage ao tipo. */
export function applyResolution(applying: Applying): void {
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
  const current = world.run(run.runId);
  if (request.kind === 'fail') {
    registerFailure({ ...applying, run: current });
    return;
  }
  if (incident.cause === 'unhandled-error') {
    const { activationId } = incident;
    leaveActivation({ world, run: current, activationId });
    return;
  }
  follow({ ...applying, run: current });
}
