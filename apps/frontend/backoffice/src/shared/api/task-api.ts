import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';
import {
  call,
  type InWorkspace,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import {
  type ActivityEntryData,
  toActivityEntry,
} from './card-extras-contract';
import {
  type FieldCheckVerdict,
  toFieldCheckVerdict,
} from './field-check-contract';
import type { FileDownload, HttpClient } from './http-client';
import type { TaskCandidate } from './task-candidates-contract';
import type {
  DecisionAction,
  DecisionReceipt,
  TaskData,
  TaskState,
  TaskValue,
} from './task-contract';
import { toDecisionReceipt, toTask, toTaskPage } from './task-contract-readers';
import { toUploadedFile, type UploadedFile } from './task-file-contract';

export interface TasksListing extends InWorkspace {
  /** O estado das tarefas; sem ele, todos. */
  readonly state?: TaskState;
  /** O quadro das tarefas; sem ele, o workspace inteiro. */
  readonly boardId?: string;
  readonly cursor?: string;
}

/** A caixa de quem está logado: só as tarefas pelas quais a pessoa responde. */
export interface MyTasksListing extends InWorkspace {
  /** O estado das tarefas; sem ele, todos. */
  readonly state?: TaskState;
  readonly cursor?: string;
}

export interface OnTask extends InWorkspace {
  /** No formato `<runId>.<activationId>`. */
  readonly taskId: string;
}

export interface TaskActivityListing extends OnTask {
  readonly cursor?: string;
}

/** Assumir ou devolver a tarefa, com a chave da intenção. */
export interface TaskCommand extends OnTask {
  readonly idempotencyKey: string;
}

/** Um pedido que altera a tarefa sobre a revisão lida dela (`If-Match`). */
export interface RevisedTaskCommand extends TaskCommand {
  readonly revision: number;
}

/** Trocar os candidatos da tarefa; quem a tinha assumido a solta. */
export interface TaskAssignment extends RevisedTaskCommand {
  /** A lista inteira, que substitui a que a tarefa tinha: de 1 a 20 candidatos, ou qualquer membro sozinho. */
  readonly candidates: readonly TaskCandidate[];
}

/** Alterar a prioridade da tarefa, de 0, a mais alta, a 10, a mais baixa. */
export interface TaskPrioritization extends RevisedTaskCommand {
  readonly priority: number;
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

/** O envio de um arquivo de um campo da tarefa, com a chave da intenção, repetida em cada nova tentativa. */
export interface TaskFileUpload extends OnTask {
  readonly idempotencyKey: string;
  readonly fieldId: string;
  /** O grupo, quando o campo é o subcampo de uma linha. */
  readonly groupId?: string;
  readonly name: string;
  /** O conteúdo em base64. */
  readonly content: string;
}

/** A conferência do valor de um campo; a chave vale para o mesmo campo com o mesmo valor. */
export interface TaskFieldCheck extends OnTask {
  readonly fieldId: string;
  /** O grupo, quando o campo é o subcampo de uma linha. */
  readonly groupId?: string;
  readonly value: string;
  readonly idempotencyKey: string;
}

/** Um arquivo de uma tarefa decidida. */
export interface TaskFileRequest extends OnTask {
  readonly fileId: string;
}

/** As tarefas humanas do serviço `task`, pelo BFF, na própria origem (`/panel-api/v1/workspaces/{ws}/tasks`). */
export interface TaskApi {
  readonly listTasks: (
    listing: TasksListing,
  ) => Promise<ApiResult<Page<TaskData>>>;
  /** A caixa de quem está logado (`me/tasks`). */
  readonly listMyTasks: (
    listing: MyTasksListing,
  ) => Promise<ApiResult<Page<TaskData>>>;
  readonly viewTask: (task: OnTask) => Promise<ApiResult<TaskData>>;
  /** O histórico da tarefa, do registro mais recente ao mais antigo, de 20 em 20, no formato do histórico do cartão. */
  readonly listActivity: (
    listing: TaskActivityListing,
  ) => Promise<ApiResult<Page<ActivityEntryData>>>;
  readonly decideTask: (
    decision: TaskDecision,
  ) => Promise<ApiResult<DecisionReceipt>>;
  readonly checkField: (
    check: TaskFieldCheck,
  ) => Promise<ApiResult<FieldCheckVerdict>>;
  readonly uploadFile: (
    upload: TaskFileUpload,
  ) => Promise<ApiResult<UploadedFile>>;
  readonly downloadFile: (
    file: TaskFileRequest,
  ) => Promise<ApiResult<FileDownload>>;
  readonly claimTask: (command: TaskCommand) => Promise<ApiResult<TaskData>>;
  readonly releaseTask: (
    command: RevisedTaskCommand,
  ) => Promise<ApiResult<TaskData>>;
  readonly assignTask: (
    assignment: TaskAssignment,
  ) => Promise<ApiResult<TaskData>>;
  readonly prioritizeTask: (
    prioritization: TaskPrioritization,
  ) => Promise<ApiResult<TaskData>>;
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

function myTasksPath(listing: MyTasksListing): string {
  const query = new URLSearchParams();
  if (listing.state) {
    query.set('state', listing.state);
  }
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${workspacePath(listing)}/me/tasks`, query });
}

function taskPath(task: OnTask): string {
  return `${tasksPath(task)}/${segment(task.taskId)}`;
}

function activityPath(listing: TaskActivityListing): string {
  const query = new URLSearchParams();
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${taskPath(listing)}/activity`, query });
}

/** Os candidatos no corpo da reatribuição: sem `id` em qualquer membro. */
function assignmentBody({ candidates }: TaskAssignment): object {
  return {
    candidates: candidates.map(({ kind, id }) =>
      id === null ? { kind } : { kind, id },
    ),
  };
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
    listMyTasks: (listing) =>
      call({
        client,
        request: { method: 'GET', path: myTasksPath(listing) },
        read: toTaskPage,
      }),
    viewTask: (task) =>
      call({
        client,
        request: { method: 'GET', path: taskPath(task) },
        read: toTask,
      }),
    listActivity: (listing) =>
      call({
        client,
        request: { method: 'GET', path: activityPath(listing) },
        read: (body) => toPage({ value: body, read: toActivityEntry }),
      }),
    decideTask: (decision) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${taskPath(decision)}/decisions`,
          body: decisionBody(decision),
          idempotencyKey: decision.idempotencyKey,
        },
        read: toDecisionReceipt,
      }),
    checkField: (check) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${taskPath(check)}/field-checks`,
          body: {
            fieldId: check.fieldId,
            groupId: check.groupId,
            value: check.value,
          },
          idempotencyKey: check.idempotencyKey,
        },
        read: toFieldCheckVerdict,
      }),
    uploadFile: (upload) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${taskPath(upload)}/files`,
          body: {
            fieldId: upload.fieldId,
            groupId: upload.groupId,
            name: upload.name,
            content: upload.content,
          },
          idempotencyKey: upload.idempotencyKey,
        },
        read: toUploadedFile,
      }),
    downloadFile: (file) =>
      client.download(
        `${taskPath(file)}/files/${segment(file.fileId)}/content`,
      ),
    claimTask: (command) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${taskPath(command)}/claims`,
          idempotencyKey: command.idempotencyKey,
        },
        read: toTask,
      }),
    releaseTask: (command) =>
      call({
        client,
        request: {
          method: 'DELETE',
          ifMatch: command.revision,
          path: `${taskPath(command)}/claims/current`,
          idempotencyKey: command.idempotencyKey,
        },
        read: toTask,
      }),
    assignTask: (assignment) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${taskPath(assignment)}/assignments`,
          ifMatch: assignment.revision,
          body: assignmentBody(assignment),
          idempotencyKey: assignment.idempotencyKey,
        },
        read: toTask,
      }),
    prioritizeTask: (prioritization) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: `${taskPath(prioritization)}/priority`,
          ifMatch: prioritization.revision,
          body: { priority: prioritization.priority },
          idempotencyKey: prioritization.idempotencyKey,
        },
        read: toTask,
      }),
  };
}
