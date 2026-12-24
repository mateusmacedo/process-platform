import { checkField, fieldCheckAskedOf } from '../execution/field-checks';
import type {
  AssigneeRecord,
  DecisionRecord,
  JsonObject,
  TaskRecord,
} from '../execution/records';
import { assignTask, claimTask, releaseTask } from '../execution/task-claims';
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
} from '../execution/task-rules';
import type { ExecutionWorld } from '../execution/world';
import { notFound, ServiceRefusal } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import { taskActivityOf } from './task-activity';
import {
  prioritizeTask,
  priorityOf,
  type TaskInWorld,
} from './task-priorities';

const OK = 200;
const CREATED = 201;
const ACCEPTED = 202;
const BAD_REQUEST = 400;
const HIGHEST_PRIORITY = 0;
const LOWEST_PRIORITY = 10;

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

/** A tarefa no formato do `TaskResponse` do `task`. */
export function taskView({ world, task }: TaskInWorld): JsonObject {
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
    assignee: { ...task.assignee },
    claim: task.claim === null ? null : { ...task.claim },
    dueAt: task.dueAt,
    item: task.item === undefined ? null : { ...task.item },
    description: task.description ?? null,
    priority: priorityOf({ world, task }),
    activityState: ACTIVITY_STATES[task.state],
    actualOwner: task.claim?.personId ?? null,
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
    .filter((task) => isVisible(task, caller));
  return {
    status: OK,
    body: {
      items: tasks.map((task) => taskView({ world, task })),
      nextCursor: null,
    },
  };
}

/** A caixa de quem pede: as tarefas dela, as de cada papel que ela tem agora e as sem responsável, numa página só. */
function listMyTasks({ world, query }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const tasks = world
    .listTasks({ state: textParam(query, 'state') })
    .filter((task) => isEligible(task, caller));
  return {
    status: OK,
    body: {
      items: tasks.map((task) => taskView({ world, task })),
      nextCursor: null,
    },
  };
}

/** A tarefa; a que quem pede não vê responde `404`, como a que não existe. */
function viewTask({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const task = world.task(params.taskId);
  if (!isVisible(task, caller)) {
    throw notFound('Tarefa não encontrada.');
  }
  return { status: OK, body: taskView({ world, task }) };
}

/** O histórico da tarefa que quem pede vê, numa página só; a que não vê responde `404`, como a leitura dela. */
function listActivity({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, READ_TASKS);
  const task = world.task(params.taskId);
  if (!isVisible(task, caller)) {
    throw notFound('Tarefa não encontrada.');
  }
  return {
    status: OK,
    body: { items: taskActivityOf({ world, task }), nextCursor: null },
  };
}

/** A pessoa assume a tarefa: `200` com a tarefa como ficou. */
function claim({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, COMPLETE_TASKS);
  const task = claimTask({ world, taskId: params.taskId, caller });
  return { status: OK, body: taskView({ world, task }) };
}

/** Quem assumiu devolve a tarefa: `200` com a tarefa como ficou. */
function release({ world, params }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, COMPLETE_TASKS);
  const task = releaseTask({ world, taskId: params.taskId, caller });
  return { status: OK, body: taskView({ world, task }) };
}

function refuseInput(message: string): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

/** Lê o responsável do corpo; o contrato já conferiu o `kind`, e o `id` é conferido aqui, como no `task`. */
function assigneeOf(body: unknown): AssigneeRecord {
  const fields = (body ?? {}) as JsonObject;
  const id =
    typeof fields.id === 'string' && fields.id.trim() !== '' ? fields.id : null;
  if (fields.kind === 'anyone') {
    if (id !== null) {
      refuseInput('A tarefa de qualquer membro não leva id.');
    }
    return { kind: 'anyone', id: null };
  }
  if (id === null) {
    refuseInput('Informe o id da pessoa ou do papel.');
  }
  return { kind: fields.kind === 'person' ? 'person' : 'role', id };
}

/** Quem distribui as tarefas troca o responsável e solta a tarefa: `200` com a tarefa como ficou. */
function assign({ world, params, body }: TaskRequest): ServiceAnswer {
  requirePermission(world.caller, ASSIGN_TASKS);
  const task = assignTask({
    world,
    taskId: params.taskId,
    assignee: assigneeOf(body),
  });
  return { status: OK, body: taskView({ world, task }) };
}

/** Lê a prioridade do corpo; a ausente ou fora da escala recusa, como no `task`. */
function priorityAskedOf(body: unknown): number {
  const { priority } = (body ?? {}) as JsonObject;
  const known =
    typeof priority === 'number' &&
    Number.isInteger(priority) &&
    priority >= HIGHEST_PRIORITY &&
    priority <= LOWEST_PRIORITY;
  if (!known) {
    refuseInput('Informe a prioridade, de 0 a 10.');
  }
  return priority;
}

/** Quem distribui as tarefas altera a prioridade: `200` com a tarefa como ficou. */
function prioritize({ world, params, body }: TaskRequest): ServiceAnswer {
  requirePermission(world.caller, ASSIGN_TASKS);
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
  requirePermission(caller, COMPLETE_TASKS);
  const receipt = decideTask({
    world,
    taskId: params.taskId,
    asked: decisionAskedOf(body),
    by: caller,
  });
  return {
    status: ACCEPTED,
    body: { ...receipt, decision: decisionView(receipt.decision) },
  };
}

/** Confere o valor de um campo na API do workspace: `200` com o veredito, inclusive a recusa. */
function checkFieldValue({ world, params, body }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, COMPLETE_TASKS);
  const verdict = checkField({
    world,
    taskId: params.taskId,
    asked: fieldCheckAskedOf(body),
    by: caller,
  });
  return { status: OK, body: { ...verdict } };
}

/** Envia um arquivo de um campo da tarefa: `201` com o que a decisão vai citar. */
function sendFile({ world, params, body }: TaskRequest): ServiceAnswer {
  const { caller } = world;
  requirePermission(caller, COMPLETE_TASKS);
  const { fileId, fieldId, name, mediaType, size } = sendTaskFile({
    world,
    taskId: params.taskId,
    asked: sendFileAskedOf(body),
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
    if (!isVisible(task, caller)) {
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
