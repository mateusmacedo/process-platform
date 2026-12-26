import { expireCapacityWait } from '../board-service/capacity-waits';
import type {
  ActivationRecord,
  AssigneeRecord,
  FieldRecord,
  IncidentCause,
  IncidentDetailRecord,
  IncidentRecord,
  InitialValue,
  JsonObject,
  OptionRecord,
  RunRecord,
  TaskRecord,
} from './records';
import { expiryOf } from './step-settings';
import { documentOf, openTask, type RunAt } from './task-opening';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';

/** O que a pessoa preenche para resolver a etapa parada: o formulário da tarefa vencida, ou o da filha que falhou. */
export interface IncidentForm {
  readonly resolution: 'complete' | 'choose';
  readonly choices: readonly OptionRecord[];
  readonly fields: readonly FieldRecord[];
  readonly initialValues: Readonly<Record<string, InitialValue>>;
}

export interface IncidentOpening extends RunAt {
  /** A ativação que parou; ela passa a esperar o incidente. */
  readonly activation: ActivationRecord;
  readonly cause: IncidentCause;
  /** A tarefa vencida, de onde vem o formulário; sem ela e sem `form`, o incidente é do marco que esperava vaga. */
  readonly task?: TaskRecord;
  /** O formulário do incidente que não vem de uma tarefa (a filha que falhou, a atividade); vale sobre o da tarefa. */
  readonly form?: IncidentForm;
  /** Por que a atividade parou, ou qual erro ficou sem captura. */
  readonly detail?: IncidentDetailRecord;
  /** O efeito incerto que a pessoa pode registrar como falha. */
  readonly acceptsFailure?: boolean;
}

function incidentOf(
  opening: IncidentOpening,
  incidentId: string,
): IncidentRecord {
  const { run, activation, cause, task } = opening;
  const form = opening.form ?? task;
  return {
    incidentId,
    runId: run.runId,
    activationId: activation.activationId,
    step: activation.step,
    stepName: activation.stepName,
    cause,
    state: 'open',
    openedAt: new Date().toISOString(),
    milestone: cause === 'capacity-expired' ? activation.milestone : null,
    taskId: task?.taskId ?? null,
    resolution: form?.resolution ?? null,
    choices: form?.choices ?? [],
    fields: form?.fields ?? [],
    initialValues: form?.initialValues ?? {},
    cardId: run.cardId,
    boardId: run.boardId,
    processId: run.processId,
    processVersion: run.processVersion,
    processName: run.processName,
    detail: opening.detail ?? null,
    acceptsFailure: opening.acceptsFailure,
    repetition: activation.repetition,
  };
}

/** O motivo no fato `run.incident-opened.v1`, como o `run` o grava: sem `code` quando o worker não deu um. */
function detailBody(detail: IncidentDetailRecord): JsonObject {
  return detail.code === null
    ? { message: detail.message }
    : { code: detail.code, message: detail.message };
}

/**
 * O id do próximo incidente da execução: `incident-<n>`, numerado por execução a partir de 1 (como o workflow), contando
 * os resolvidos e os fechados. Duas execuções diferentes têm, cada uma, o seu `incident-1`.
 */
function nextIncidentId({ world, run }: RunAt): string {
  const opened = world.incidents.filter(
    (candidate) => candidate.runId === run.runId,
  );
  return `incident-${opened.length + 1}`;
}

/**
 * A etapa parou: a ativação mantém o id e passa a esperar o incidente (sem tarefa nem marco), e a linha do tempo ganha
 * `run.incident-opened.v1`, gravado pelo sistema.
 */
export function openIncident(opening: IncidentOpening): IncidentRecord {
  const { world, run, activation } = opening;
  const incident = incidentOf(opening, nextIncidentId({ world, run }));
  const parked: ActivationRecord = {
    ...activation,
    taskId: null,
    waiting: 'incident',
    incidentId: incident.incidentId,
    childRunId: undefined,
    activityTitle: undefined,
  };
  world.saveRun({
    ...run,
    activations: run.activations.map((candidate) =>
      candidate.activationId === activation.activationId ? parked : candidate,
    ),
  });
  world.addIncident(incident);
  world.record({
    run,
    type: 'run.incident-opened.v1',
    body: {
      runId: run.runId,
      incidentId: incident.incidentId,
      activationId: incident.activationId,
      step: incident.step,
      stepName: incident.stepName,
      cause: incident.cause,
      ...(incident.milestone === null ? {} : { milestone: incident.milestone }),
      ...(incident.detail === null
        ? {}
        : { detail: detailBody(incident.detail) }),
    },
    actor: SYSTEM_ACTOR,
  });
  return incident;
}

export interface TaskReopening extends RunAt {
  /** A ativação que sai: a da tarefa vencida ou a do incidente. */
  readonly activationId: string;
  /** A tarefa vencida, de onde vêm o formulário e os valores iniciais. */
  readonly task: TaskRecord;
  readonly assignee: AssigneeRecord;
}

interface DueAtOf extends RunAt {
  readonly task: TaskRecord;
}

/** Quando a tarefa reaberta vence: o prazo do bloco contado de agora; sem prazo, ela não vence. */
function dueAtOf({ world, run, task }: DueAtOf): string | undefined {
  const { dueInMs } = expiryOf({
    document: documentOf({ world, run }),
    step: task.step,
  });
  return dueInMs === null
    ? undefined
    : new Date(Date.now() + dueInMs).toISOString();
}

/**
 * A etapa abre de novo (`task.dispatched.v1`): tarefa e ativação novas no lugar da anterior, com o responsável dado, os
 * mesmos valores iniciais e o prazo do bloco contado de agora.
 */
export function reopenTask({
  world,
  run,
  activationId,
  task,
  assignee,
}: TaskReopening): void {
  const opened = openTask({
    world,
    run,
    scripted: {
      step: task.step,
      initialValues: task.initialValues,
      assignee,
      dueAt: dueAtOf({ world, run, task }),
    },
    item: task.item,
    repetition: task.repetition,
  });
  const current = world.run(run.runId);
  world.saveRun({
    ...current,
    activations: current.activations.map((candidate) =>
      candidate.activationId === activationId ? opened : candidate,
    ),
  });
}

export interface CapacityExpiry {
  readonly world: ExecutionWorld;
  readonly cardId: string;
}

function parkedOn(run: RunRecord, milestone: string): ActivationRecord {
  const found = run.activations.find(
    (candidate) =>
      candidate.waiting === 'milestone' && candidate.milestone === milestone,
  );
  if (found === undefined) {
    throw new Error(
      `A execução ${run.runId} não espera o marco ${milestone} para abrir o incidente.`,
    );
  }
  return found;
}

/**
 * O prazo da espera por vaga do card venceu: o `board` marca a falha no card (`card.capacity-wait-expired.v1`) e o `run`,
 * que recebe a mensagem, abre o incidente na etapa que esperava o marco (`capacity-expired`).
 */
export function expireCapacityWaitWithIncident({
  world,
  cardId,
}: CapacityExpiry): IncidentRecord {
  const wait = world.board.cards.find(
    (candidate) => candidate.id === cardId,
  )?.capacityWait;
  if (wait === undefined || wait === null) {
    throw new Error(`O card ${cardId} não espera vaga para o prazo vencer.`);
  }
  expireCapacityWait({ world: world.board, cardId });
  const run = world.run(wait.runId);
  return openIncident({
    world,
    run,
    activation: parkedOn(run, wait.milestone),
    cause: 'capacity-expired',
  });
}
