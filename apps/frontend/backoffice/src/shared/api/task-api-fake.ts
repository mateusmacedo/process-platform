import { FILE_TYPES, mediaTypeOf } from '@/shared/process/file-types';

import { type ApiFailure, type ApiResult, succeeded } from './api-result';
import type { Page } from './board-contract';
import type { ActivityEntryData } from './card-extras-contract';
import type { FieldCheckVerdict } from './field-check-contract';
import type {
  MyTasksListing,
  TaskApi,
  TaskAssignment,
  TaskCommand,
  TaskDecision,
  TaskFieldCheck,
  TaskFileRequest,
  TaskFileUpload,
  TasksListing,
} from './task-api';
import {
  assigned,
  claimed,
  decided,
  FAKE_CALLER,
  type FakeCaller,
  isEligible,
  isVisible,
  matches,
  NOT_FOUND,
  type RuleParams,
  released,
  type TaskChange,
  taskRefusal,
} from './task-api-fake-rules';
import { ANYONE, type TaskData } from './task-contract';

/** Quando as tarefas do falso abriram. */
export const FAKE_TASK_OPENED_AT = '2026-12-10T09:30:00.000Z';
const DEFAULT_PAGE_SIZE = 20;

type TaskOperation = keyof TaskApi;

export interface FakeTaskOptions {
  /** Quem chama; por padrão, `FAKE_CALLER`, que vê todas as tarefas. */
  readonly caller?: FakeCaller;
  /** As pessoas que participam do workspace; sem a lista, toda pessoa participa. */
  readonly members?: readonly string[];
  /** O relógio do prazo; por padrão, o de agora. */
  readonly now?: () => Date;
}

/**
 * O serviço `task` simulado em memória, com as regras que a tela sente (`task-api-fake-rules.ts`): estado, prazo,
 * responsável, posse e página.
 */
export interface FakeTaskApi extends TaskApi {
  /** As tarefas guardadas, na ordem em que entraram. */
  readonly tasks: () => readonly TaskData[];
  /** As decisões recebidas, como chegaram, na ordem. */
  readonly decisions: readonly TaskDecision[];
  /** As listagens do workspace pedidas, como chegaram, na ordem. */
  readonly listings: readonly TasksListing[];
  /** As listagens da caixa pedidas, como chegaram, na ordem. */
  readonly myListings: readonly MyTasksListing[];
  readonly claims: readonly TaskCommand[];
  readonly releases: readonly TaskCommand[];
  readonly assignments: readonly TaskAssignment[];
  readonly uploads: readonly TaskFileUpload[];
  /** As conferências pedidas, como chegaram, na ordem. */
  readonly checks: readonly TaskFieldCheck[];
  /** O veredito das próximas conferências; o padrão é aceito. */
  readonly setVerdict: (verdict: FieldCheckVerdict) => void;
  readonly downloads: readonly TaskFileRequest[];
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: TaskOperation, failure: ApiFailure) => void;
  readonly setPageSize: (size: number) => void;
  /** O histórico que a tarefa passa a ter, do registro mais recente ao mais antigo. */
  readonly setActivity: (
    taskId: string,
    entries: readonly ActivityEntryData[],
  ) => void;
  /** Põe uma tarefa nova, como se o processo tivesse chegado a outra etapa. */
  readonly add: (task: TaskData) => void;
}

/** Uma tarefa aberta de etapa simples, sem responsável, sem prazo e livre, com o que o teste não informar. */
export function fakeTask(overrides: Partial<TaskData> = {}): TaskData {
  const taskId = overrides.taskId ?? 'run-1.a-1';
  return {
    taskId,
    runId: taskId.split('.')[0] ?? 'run-1',
    cardId: 'card-1',
    boardId: 'board-1',
    processId: 'p-1',
    processVersion: 1,
    step: 'step-1',
    stepName: 'Revisar contrato',
    state: 'open',
    nodeKind: 'task',
    resolution: 'complete',
    choices: [],
    exceptions: [],
    fields: [],
    initialValues: {},
    decision: null,
    openedAt: FAKE_TASK_OPENED_AT,
    rejection: null,
    assignee: ANYONE,
    claim: null,
    dueAt: null,
    ...overrides,
  };
}

interface PageParams<T> {
  readonly found: readonly T[];
  readonly cursor?: string;
}

interface ApplyParams<T> {
  readonly taskId: string;
  /** A regra do serviço, sobre a tarefa que quem chama vê, com quem chama, a hora e os membros. */
  readonly rule: (on: RuleParams) => TaskChange<T>;
}

export function fakeTaskApi(
  seeds: readonly TaskData[] = [],
  options: FakeTaskOptions = {},
): FakeTaskApi {
  const { caller = FAKE_CALLER, members, now = () => new Date() } = options;
  const store: TaskData[] = [...seeds];
  const failures = new Map<TaskOperation, ApiFailure>();
  const decisions: TaskDecision[] = [];
  const listings: TasksListing[] = [];
  const myListings: MyTasksListing[] = [];
  const claims: TaskCommand[] = [];
  const releases: TaskCommand[] = [];
  const assignments: TaskAssignment[] = [];
  const uploads: TaskFileUpload[] = [];
  const downloads: TaskFileRequest[] = [];
  const checks: TaskFieldCheck[] = [];
  let verdict: FieldCheckVerdict = { result: 'accepted', message: null };
  const activities = new Map<string, readonly ActivityEntryData[]>();
  let pageSize = DEFAULT_PAGE_SIZE;

  function failure(operation: TaskOperation): ApiFailure | undefined {
    const queued = failures.get(operation);
    failures.delete(operation);
    return queued;
  }

  function page<T>({ found, cursor }: PageParams<T>): Page<T> {
    const start = cursor ? Number(cursor) : 0;
    const end = start + pageSize;
    return {
      items: found.slice(start, end),
      nextCursor: end < found.length ? String(end) : null,
    };
  }

  function visibleTask(taskId: string): number {
    const position = store.findIndex((task) => task.taskId === taskId);
    const task = store[position];
    return task !== undefined && isVisible({ task, caller }) ? position : -1;
  }

  /** Aplica a regra à tarefa que quem chama vê e guarda a tarefa como ela fica; a que ele não vê é `404`. */
  function apply<T>({ taskId, rule }: ApplyParams<T>): ApiResult<T> {
    const position = visibleTask(taskId);
    const task = store[position];
    if (task === undefined) {
      return NOT_FOUND;
    }
    const outcome = rule({ task, context: { caller, now: now(), members } });
    if (!outcome.ok) {
      return outcome;
    }
    store[position] = outcome.task;
    return succeeded(outcome.response);
  }

  function assign(assignment: TaskAssignment): ApiResult<TaskData> {
    if (!caller.assigns) {
      return taskRefusal({ status: 403, code: 'forbidden' });
    }
    return apply({
      taskId: assignment.taskId,
      rule: (on) => assigned({ ...on, assignment }),
    });
  }

  return {
    tasks: () => [...store],
    decisions,
    listings,
    myListings,
    claims,
    releases,
    assignments,
    uploads,
    downloads,
    checks,
    setVerdict: (next) => {
      verdict = next;
    },
    failNext: (operation, refusal) => failures.set(operation, refusal),
    setPageSize: (size) => {
      pageSize = size;
    },
    setActivity: (taskId, entries) => {
      activities.set(taskId, entries);
    },
    add: (task) => {
      store.push(task);
    },
    listTasks: async (listing) => {
      listings.push(listing);
      const found = store.filter(
        (task) => matches({ task, listing }) && isVisible({ task, caller }),
      );
      const read = page({ found, cursor: listing.cursor });
      return failure('listTasks') ?? succeeded(read);
    },
    listMyTasks: async (listing) => {
      myListings.push(listing);
      const found = store.filter(
        (task) => matches({ task, listing }) && isEligible({ task, caller }),
      );
      const read = page({ found, cursor: listing.cursor });
      return failure('listMyTasks') ?? succeeded(read);
    },
    viewTask: async (on) => {
      const found = store[visibleTask(on.taskId)];
      return failure('viewTask') ?? (found ? succeeded(found) : NOT_FOUND);
    },
    listActivity: async (listing) => {
      const found = activities.get(listing.taskId) ?? [];
      const read = page({ found, cursor: listing.cursor });
      return failure('listActivity') ?? succeeded(read);
    },
    decideTask: async (decision) => {
      decisions.push(decision);
      return (
        failure('decideTask') ??
        apply({
          taskId: decision.taskId,
          rule: (on) => decided({ ...on, decision }),
        })
      );
    },
    claimTask: async (command) => {
      claims.push(command);
      return (
        failure('claimTask') ?? apply({ taskId: command.taskId, rule: claimed })
      );
    },
    releaseTask: async (command) => {
      releases.push(command);
      return (
        failure('releaseTask') ??
        apply({ taskId: command.taskId, rule: released })
      );
    },
    assignTask: async (assignment) => {
      assignments.push(assignment);
      return failure('assignTask') ?? assign(assignment);
    },
    checkField: async (check) => {
      checks.push(check);
      return failure('checkField') ?? succeeded(verdict);
    },
    uploadFile: async (upload) => {
      uploads.push(upload);
      return (
        failure('uploadFile') ??
        succeeded({
          fileId: `file-${uploads.length}`,
          fieldId: upload.fieldId,
          name: upload.name,
          mediaType:
            mediaTypeOf({ name: upload.name, types: FILE_TYPES }) ??
            'application/octet-stream',
          size: atob(upload.content).length,
        })
      );
    },
    downloadFile: async (file) => {
      downloads.push(file);
      return (
        failure('downloadFile') ??
        succeeded({ blob: new Blob(['abc']), fileName: 'contrato.pdf' })
      );
    },
  };
}
