import { FILE_TYPES, mediaTypeOf } from '@/shared/process/file-types';

import { type ApiFailure, type ApiResult, succeeded } from './api-result';
import type { Page } from './board-contract';
import type { ActivityEntryData } from './card-extras-contract';
import type { FieldCheckVerdict } from './field-check-contract';
import type {
  MyTasksListing,
  RevisedTaskCommand,
  TaskApi,
  TaskAssignment,
  TaskCommand,
  TaskDecision,
  TaskFieldCheck,
  TaskFileRequest,
  TaskFileUpload,
  TaskPrioritization,
  TasksListing,
} from './task-api';
import { withoutProcessData } from './task-api-fake-brief';
import {
  ACTIVITY_STATES,
  assigned,
  claimed,
  decided,
  FAKE_CALLER,
  type FakeCaller,
  isEligible,
  isVisible,
  matches,
  NOT_FOUND,
  prioritized,
  type RuleParams,
  released,
  STALE_REVISION,
  seenBy,
  type TaskChange,
  taskRefusal,
} from './task-api-fake-rules';
import { DEFAULT_PRIORITY } from './task-attributes-contract';
import { ANY_MEMBER } from './task-candidates-contract';
import type { TaskData } from './task-contract';

const FAKE_STEP_NAME = 'Revisar contrato';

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
 * candidatos, posse e página. O `eligible` de cada tarefa sai de quem chama, e não da semente, como no `task`.
 */
export interface FakeTaskApi extends TaskApi {
  /** As tarefas guardadas, na ordem em que entraram, como quem chama as vê. */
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
  readonly prioritizations: readonly TaskPrioritization[];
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

/**
 * Uma tarefa aberta de etapa simples, de qualquer membro, sem prazo, livre e na prioridade padrão, pela qual quem a lê
 * responde, com o que o teste não informar; o estado do ciclo de vida e o dono efetivo saem do estado e da posse, e o
 * assunto, do nome da etapa, como no `task`.
 */
export function fakeTask(overrides: Partial<TaskData> = {}): TaskData {
  const taskId = overrides.taskId ?? 'run-1.a-1';
  const state = overrides.state ?? 'open';
  return {
    taskId,
    revision: 1,
    runId: taskId.split('.')[0] ?? 'run-1',
    cardId: 'card-1',
    boardId: 'board-1',
    processId: 'p-1',
    processVersion: 1,
    step: 'step-1',
    stepName: FAKE_STEP_NAME,
    state,
    nodeKind: 'task',
    resolution: 'complete',
    choices: [],
    exceptions: [],
    fields: [],
    initialValues: {},
    decision: null,
    openedAt: FAKE_TASK_OPENED_AT,
    rejection: null,
    candidates: [ANY_MEMBER],
    eligible: true,
    claim: null,
    dueAt: null,
    priority: DEFAULT_PRIORITY,
    activityState: ACTIVITY_STATES[state],
    actualOwner: overrides.claim?.personId ?? null,
    subject: overrides.stepName ?? FAKE_STEP_NAME,
    ...overrides,
  };
}

interface PageParams<T> {
  readonly found: readonly T[];
  readonly cursor?: string;
}

interface ApplyParams<T> {
  readonly taskId: string;
  /** A revisão que o pedido leva em `If-Match`; sem ela, a rota não a exige. */
  readonly revision?: number;
  /** A regra do serviço, sobre a tarefa que quem chama vê, com quem chama, a hora e os membros. */
  readonly rule: (on: RuleParams) => TaskChange<T>;
}

export function fakeTaskApi(
  seeds: readonly TaskData[] = [],
  options: FakeTaskOptions = {},
): FakeTaskApi {
  const { caller = FAKE_CALLER, members, now = () => new Date() } = options;
  const store: TaskData[] = seeds.map((task) => seenBy({ task, caller }));
  const failures = new Map<TaskOperation, ApiFailure>();
  const decisions: TaskDecision[] = [];
  const listings: TasksListing[] = [];
  const myListings: MyTasksListing[] = [];
  const claims: TaskCommand[] = [];
  const releases: RevisedTaskCommand[] = [];
  const assignments: TaskAssignment[] = [];
  const prioritizations: TaskPrioritization[] = [];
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
  function apply<T>(params: ApplyParams<T>): ApiResult<T> {
    const { taskId, revision, rule } = params;
    const position = visibleTask(taskId);
    const task = store[position];
    if (task === undefined) {
      return NOT_FOUND;
    }
    if (revision !== undefined && revision !== task.revision) {
      return STALE_REVISION;
    }
    const outcome = rule({ task, context: { caller, now: now(), members } });
    if (!outcome.ok) {
      return outcome;
    }
    store[position] = outcome.task;
    return succeeded(outcome.response);
  }

  /** Aplica a regra que só quem distribui as tarefas (`tasks:assign`) pode pedir: reatribuir e priorizar. */
  function distribute(params: ApplyParams<TaskData>): ApiResult<TaskData> {
    if (!caller.assigns) {
      return taskRefusal({ status: 403, code: 'forbidden' });
    }
    return apply(params);
  }

  return {
    tasks: () => [...store],
    decisions,
    listings,
    myListings,
    claims,
    releases,
    assignments,
    prioritizations,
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
      store.push(seenBy({ task, caller }));
    },
    listTasks: async (listing) => {
      listings.push(listing);
      const found = store.filter(
        (task) => matches({ task, listing }) && isVisible({ task, caller }),
      );
      const items = found.map(withoutProcessData);
      const read = page({ found: items, cursor: listing.cursor });
      return failure('listTasks') ?? succeeded(read);
    },
    listMyTasks: async (listing) => {
      myListings.push(listing);
      const found = store.filter(
        (task) => matches({ task, listing }) && isEligible({ task, caller }),
      );
      const items = found.map(withoutProcessData);
      const read = page({ found: items, cursor: listing.cursor });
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
        apply({
          taskId: command.taskId,
          revision: command.revision,
          rule: released,
        })
      );
    },
    assignTask: async (assignment) => {
      assignments.push(assignment);
      return (
        failure('assignTask') ??
        distribute({
          taskId: assignment.taskId,
          revision: assignment.revision,
          rule: (on) => assigned({ ...on, assignment }),
        })
      );
    },
    prioritizeTask: async (prioritization) => {
      prioritizations.push(prioritization);
      return (
        failure('prioritizeTask') ??
        distribute({
          taskId: prioritization.taskId,
          revision: prioritization.revision,
          rule: (on) => prioritized({ ...on, prioritization }),
        })
      );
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
