import type {
  DecisionRecord,
  JsonObject,
  TaskRecord,
} from '../execution/records';
import { decideTask, decisionAskedOf } from '../execution/task-decisions';
import type { ExecutionWorld } from '../execution/world';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';

const OK = 200;
const ACCEPTED = 202;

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
  };
}

/** A tarefa no formato do `TaskResponse` do `task`. */
export function taskView(task: TaskRecord): JsonObject {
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
  };
}

function textParam(query: URLSearchParams, name: string): string | undefined {
  const value = query.get(name);
  return value === null || value === '' ? undefined : value;
}

/** As tarefas do workspace, numa página só, com os filtros pela situação e pelo quadro feitos no serviço. */
function listTasks({ world, query }: TaskRequest): ServiceAnswer {
  const tasks = world.listTasks({
    state: textParam(query, 'state'),
    boardId: textParam(query, 'boardId'),
  });
  return {
    status: OK,
    body: { items: tasks.map(taskView), nextCursor: null },
  };
}

function viewTask({ world, params }: TaskRequest): ServiceAnswer {
  return { status: OK, body: taskView(world.task(params.taskId)) };
}

/** A decisão: `202` com o recibo; a tarefa e a execução já mudaram quando o painel lê de novo. */
function decide({ world, params, body }: TaskRequest): ServiceAnswer {
  const receipt = decideTask({
    world,
    taskId: params.taskId,
    asked: decisionAskedOf(body),
  });
  return {
    status: ACCEPTED,
    body: { ...receipt, decision: decisionView(receipt.decision) },
  };
}

/** Os handlers do `task`, pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export const TASK_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'get /tasks': listTasks,
  'get /tasks/{taskId}': viewTask,
  'post /tasks/{taskId}/decisions': decide,
};
