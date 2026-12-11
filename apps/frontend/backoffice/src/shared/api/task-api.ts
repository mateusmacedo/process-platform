import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import {
  call,
  type InWorkspace,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient } from './http-client';
import {
  type DecisionAction,
  type DecisionReceipt,
  type TaskData,
  type TaskState,
  type TaskValue,
  toDecisionReceipt,
  toTask,
  toTaskPage,
} from './task-contract';

export interface TasksListing extends InWorkspace {
  /** O estado das tarefas; sem ele, todos. */
  readonly state?: TaskState;
  /** O quadro das tarefas; sem ele, o workspace inteiro. */
  readonly boardId?: string;
  readonly cursor?: string;
}

export interface OnTask extends InWorkspace {
  /** No formato `<runId>.<activationId>`. */
  readonly taskId: string;
}

/** A decisão de uma pessoa sobre a tarefa, com a chave da intenção, repetida em cada nova tentativa. */
export interface TaskDecision extends OnTask {
  readonly idempotencyKey: string;
  readonly action: DecisionAction;
  /** Os caminhos escolhidos; mais de um só na decisão inclusiva. */
  readonly exits?: readonly string[];
  /** Os valores dos campos, pelo id do campo. */
  readonly values?: Readonly<Record<string, TaskValue>>;
  readonly note?: string;
  /** A exceção acionada, na ação `raise`. */
  readonly exception?: string;
}

/** As tarefas humanas do serviço `task`, pelo BFF, na própria origem (`/panel-api/v1/workspaces/{ws}/tasks`). */
export interface TaskApi {
  readonly listTasks: (
    listing: TasksListing,
  ) => Promise<ApiResult<Page<TaskData>>>;
  readonly viewTask: (task: OnTask) => Promise<ApiResult<TaskData>>;
  readonly decideTask: (
    decision: TaskDecision,
  ) => Promise<ApiResult<DecisionReceipt>>;
}

function tasksPath(on: InWorkspace): string {
  return `${workspacePath(on)}/tasks`;
}

function listingPath(listing: TasksListing): string {
  const query = new URLSearchParams();
  if (listing.state) {
    query.set('state', listing.state);
  }
  if (listing.boardId) {
    query.set('boardId', listing.boardId);
  }
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: tasksPath(listing), query });
}

function decisionBody(decision: TaskDecision): object {
  return {
    action: decision.action,
    ...(decision.exits === undefined ? {} : { exits: decision.exits }),
    ...(decision.values === undefined ? {} : { values: decision.values }),
    ...(decision.note === undefined ? {} : { note: decision.note }),
    ...(decision.exception === undefined
      ? {}
      : { exception: decision.exception }),
  };
}

/** O cliente de tarefas sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createTaskApi(client: HttpClient): TaskApi {
  return {
    listTasks: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toTaskPage,
      }),
    viewTask: (task) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${tasksPath(task)}/${segment(task.taskId)}`,
        },
        read: toTask,
      }),
    decideTask: (decision) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${tasksPath(decision)}/${segment(decision.taskId)}/decisions`,
          body: decisionBody(decision),
          idempotencyKey: decision.idempotencyKey,
        },
        read: toDecisionReceipt,
      }),
  };
}
