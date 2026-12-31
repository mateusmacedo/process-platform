import { checkField, fieldCheckAskedOf } from '../execution/field-checks';
import type {
  DecisionRecord,
  JsonObject,
  TaskRecord,
} from '../execution/records';
import { repetitionView } from '../execution/repetition-views';
import type { TaskInWorld } from '../execution/task-candidates';
import {
  assignCandidates,
  claimTask,
  releaseTask,
} from '../execution/task-claims';
import { decideTask, decisionAskedOf } from '../execution/task-decisions';
import {
  decidedFileOf,
  sendFileAskedOf,
  sendTaskFile,
} from '../execution/task-files';
import {
  ASSIGN_TASKS,
  COMPLETE_TASKS,
  isEligible,
  isVisible,
  READ_RUNS,
  READ_TASKS,
  requirePermission,
  requireResponsible,
} from '../execution/task-rules';
import type { ExecutionWorld } from '../execution/world';
import { requireRevision, revisionOf } from '../revisions';
import { notFound } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import { taskActivityOf } from './task-activity';
import { taskBriefOf } from './task-brief';
import { prioritizeTask } from './task-priorities';
import { taskProcessDataOf } from './task-process-data';
import { candidatesAskedOf, priorityAskedOf } from './task-request';

const OK = 200;
const CREATED = 201;
const ACCEPTED = 202;

/** O estado do ciclo de vida da atividade, que o `task` tira do estado da tarefa. */
const ACTIVITY_STATES: Readonly<Record<TaskRecord['state'], string>> = {
  open: 'active',
  blocked: 'active',
  decided: 'completed',
  superseded: 'terminated',
  closed: 'terminated',
  expired: 'terminated',
};

type TaskRequest = ServiceRequest<ExecutionWorld>;

function decisionView(decision: DecisionRecord): JsonObject {
  return {
    action: decision.action,
    exits: [...decision.exits],
    values: { ...decision.values },
    note: decision.note,
    exception: decision.exception,
    decidedBy: decision.decidedBy,
    decidedAt: decision.decidedAt,
    ...(decision.uncheckedFields === undefined
      ? {}
      : { uncheckedFields: [...decision.uncheckedFields] }),
  };
}

/** A tarefa no formato do `TaskResponse` do `task`, com a conta de se quem pede responde por ela. */
export function taskView({ world, task }: TaskInWorld): JsonObject {
  const { candidates } = task;
  return {
    taskId: task.taskId,
    runId: task.runId,
    cardId: task.cardId,
    boardId: task.boardId,
    processId: task.processId,
    processVersion: task.processVersion,
    step: task.step,
    stepName: task.stepName,
    state: task.state,
    nodeKind: task.nodeKind,
    resolution: task.resolution,
    choices: task.choices.map((choice) => ({ ...choice })),
    exceptions: task.exceptions.map((exception) => ({ ...exception })),
    fields: task.fields.map((field) => ({
      ...field,
      options: [...field.options],
    })),
    initialValues: { ...task.initialValues },
    decision: task.decision === null ? null : decisionView(task.decision),
    openedAt: task.openedAt,
    rejection: task.rejection,
    candidates: candidates.map(({ kind, id }) => ({ kind, id })),
    eligible: isEligible({ world, task, caller: world.caller }),
    claim: task.claim === null ? null : { ...task.claim },
    dueAt: task.dueAt,
    item: task.item === undefined ? null : { ...task.item },
    description: task.description ?? null,
    ...taskBriefOf({ world, task }),
    priority: task.priority,
    revision: revisionOf(task),
    activityState: ACTIVITY_STATES[task.state],
    actualOwner: task.claim?.personId ?? null,
    ...repetitionView(task),
  };
}

function textParam(query: URLSearchParams, name: string): string | undefined {
  const value = query.get(name);
  return value === null || value === '' ? undefined : value;
}

/**
 * As tarefas do workspace que quem pede vê (todas para quem tem `tasks:assign`), numa página só, com os filtros pela
 * situação e pelo quadro feitos no serviço.
 */
function listTasks({ world, query }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const tasks = world
    .listTasks({
      state: textParam(query, 'state'),
      boardId: textParam(query, 'boardId'),
    })
    .filter((task) => isVisible({ world, task, caller }));
  return {
    status: OK,
    body: {
      items: tasks.map((task) => taskView({ world, task })),
      nextCursor: null,
    },
  };
}

/** A caixa de quem pede: cada tarefa de que a pessoa é candidata agora, uma vez só, numa página só. */
function listMyTasks({ world, query }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const tasks = world
    .listTasks({ state: textParam(query, 'state') })
    .filter((task) => isEligible({ world, task, caller }));
  return {
    status: OK,
    body: {
      items: tasks.map((task) => taskView({ world, task })),
      nextCursor: null,
    },
  };
}

/**
 * A tarefa com os dados do processo, que só o detalhe traz; a que quem pede não vê responde `404`, como a que não
 * existe.
 */
function viewTask({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const task = world.task(params.taskId);
  if (!isVisible({ world, task, caller })) {
    throw notFound('Tarefa não encontrada.');
  }
  return {
    status: OK,
    body: {
      ...taskView({ world, task }),
      ...taskProcessDataOf({ world, task }),
    },
  };
}

/** O histórico da tarefa que quem pede vê, numa página só; a que não vê responde `404`, como a leitura dela. */
function listActivity({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const task = world.task(params.taskId);
  if (!isVisible({ world, task, caller })) {
    throw notFound('Tarefa não encontrada.');
  }
  return {
    status: OK,
    body: { items: taskActivityOf({ world, task }), nextCursor: null },
  };
}

interface TaskRevisionCheck {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly ifMatch: number | null;
}

function requireTaskRevision({ world, taskId, ifMatch }: TaskRevisionCheck) {
  requireRevision({ ifMatch, current: revisionOf(world.task(taskId)) });
}

/** A pessoa assume a tarefa: `200` com a tarefa como ficou. */
function claim({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, COMPLETE_TASKS);
  const task = claimTask({ world, taskId: params.taskId, caller });
  return { status: OK, body: taskView({ world, task }) };
}

/** Quem assumiu devolve a tarefa: `200` com a tarefa como ficou. */
function release({ world, params, ifMatch }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, COMPLETE_TASKS);
  requireTaskRevision({ world, taskId: params.taskId, ifMatch });
  const task = releaseTask({ world, taskId: params.taskId, caller });
  return { status: OK, body: taskView({ world, task }) };
}

/** Quem distribui as tarefas troca os candidatos e solta a tarefa: `200` com a tarefa como ficou. */
function assign({ world, params, body, ifMatch }: TaskRequest): ServiceAnswer {
  requirePermission(world.caller, ASSIGN_TASKS);
  requireTaskRevision({ world, taskId: params.taskId, ifMatch });
  const task = assignCandidates({
    world,
    taskId: params.taskId,
    candidates: candidatesAskedOf(body),
  });
  return { status: OK, body: taskView({ world, task }) };
}

/** Quem distribui as tarefas altera a prioridade: `200` com a tarefa como ficou. */
function prioritize({
  world,
  params,
  body,
  ifMatch,
}: TaskRequest): ServiceAnswer {
  requirePermission(world.caller, ASSIGN_TASKS);
  requireTaskRevision({ world, taskId: params.taskId, ifMatch });
  const task = prioritizeTask({
    world,
    taskId: params.taskId,
    priority: priorityAskedOf(body),
  });
  return { status: OK, body: taskView({ world, task }) };
}

/** A decisão: `202` com o recibo; a tarefa e a execução já mudaram quando o painel lê de novo. */
function decide({ world, params, body }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  const { taskId } = params;
  requirePermission(caller, COMPLETE_TASKS);
  const asked = decisionAskedOf(body);
  requireResponsible({ world, task: world.task(taskId), caller });
  const receipt = decideTask({ world, taskId, asked, by: caller });
  return {
    status: ACCEPTED,
    body: { ...receipt, decision: decisionView(receipt.decision) },
  };
}

/** Confere o valor de um campo na API do workspace: `200` com o veredito, inclusive a recusa. Sem veredito da API, a chave fica livre, como no `task`. */
function checkFieldValue({ world, params, body }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  const { taskId } = params;
  requirePermission(caller, COMPLETE_TASKS);
  const asked = fieldCheckAskedOf(body);
  requireResponsible({ world, task: world.task(taskId), caller });
  const verdict = checkField({ world, taskId, asked, by: caller });
  return {
    status: OK,
    body: { ...verdict },
    releasesKey: verdict.result === 'unavailable',
  };
}

/** Envia um arquivo de um campo da tarefa: `201` com o que a decisão vai citar. */
function sendFile({ world, params, body }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  const { taskId } = params;
  requirePermission(caller, COMPLETE_TASKS);
  const asked = sendFileAskedOf(body);
  requireResponsible({ world, task: world.task(taskId), caller });
  const { fileId, fieldId, name, mediaType, size } = sendTaskFile({
    world,
    taskId,
    asked,
    by: caller,
  });
  return {
    status: CREATED,
    body: { fileId, fieldId, name, mediaType, size },
  };
}

/** O conteúdo do arquivo que a decisão usa, para quem vê a tarefa ou acompanha as execuções. */
function downloadFile({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  const task = world.task(params.taskId);
  if (!caller.permissions.has(READ_RUNS)) {
    requirePermission(caller, READ_TASKS);
    if (!isVisible({ world, task, caller })) {
      throw notFound('Tarefa não encontrada.');
    }
  }
  const { content, name } = decidedFileOf({
    world,
    task,
    fileId: params.fileId,
  });
  return {
    status: OK,
    binary: { content, name, mediaType: 'application/octet-stream' },
  };
}

/** Os handlers do `task`, pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export const TASK_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'get /me/tasks': listMyTasks,
  'get /tasks': listTasks,
  'get /tasks/{taskId}': viewTask,
  'get /tasks/{taskId}/activity': listActivity,
  'post /tasks/{taskId}/assignments': assign,
  'post /tasks/{taskId}/claims': claim,
  'delete /tasks/{taskId}/claims/current': release,
  'post /tasks/{taskId}/decisions': decide,
  'post /tasks/{taskId}/field-checks': checkFieldValue,
  'post /tasks/{taskId}/files': sendFile,
  'get /tasks/{taskId}/files/{fileId}/content': downloadFile,
  'put /tasks/{taskId}/priority': prioritize,
};
