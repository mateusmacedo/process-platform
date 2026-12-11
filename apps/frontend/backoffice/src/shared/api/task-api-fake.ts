import {
  type ApiFailure,
  type ApiResult,
  failed,
  kindOfStatus,
  succeeded,
} from './api-result';
import type { Page } from './board-contract';
import type { TaskApi, TaskDecision, TasksListing } from './task-api';
import type {
  DecisionReceipt,
  TaskData,
  TaskDecisionData,
} from './task-contract';

/** Quando as tarefas do falso abriram e quando a decisão foi gravada. */
export const FAKE_TASK_OPENED_AT = '2026-12-10T09:30:00.000Z';
export const FAKE_DECIDED_AT = '2026-12-10T12:00:00.000Z';
const FAKE_DECIDER = 'person-1';
const DEFAULT_PAGE_SIZE = 20;

type TaskOperation = keyof TaskApi;

/** O serviço `task` simulado em memória, com as regras que a tela sente: estado da tarefa, pausa e página. */
export interface FakeTaskApi extends TaskApi {
  /** As tarefas guardadas, na ordem em que entraram. */
  readonly tasks: () => readonly TaskData[];
  /** As decisões recebidas, como chegaram, na ordem. */
  readonly decisions: readonly TaskDecision[];
  /** As listagens pedidas, como chegaram, na ordem. */
  readonly listings: readonly TasksListing[];
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: TaskOperation, failure: ApiFailure) => void;
  readonly setPageSize: (size: number) => void;
  /** Põe uma tarefa nova, como se o processo tivesse chegado a outra etapa. */
  readonly add: (task: TaskData) => void;
}

/** Uma tarefa aberta de etapa simples, com o que o teste não informar. */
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
    ...overrides,
  };
}

export interface TaskRefusalParams {
  readonly status: number;
  readonly code: string;
  /** O motivo que o serviço escreveu; sem ele, o próprio `code`. */
  readonly title?: string;
}

/** Uma recusa do `task` com o `code` e o status dados. */
export function taskRefusal(params: TaskRefusalParams): ApiFailure {
  const { status, code, title = code } = params;
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title, status },
  });
}

interface MatchParams {
  readonly task: TaskData;
  readonly listing: TasksListing;
}

function matches({ task, listing }: MatchParams): boolean {
  if (listing.state && task.state !== listing.state) {
    return false;
  }
  return !listing.boardId || task.boardId === listing.boardId;
}

function decisionOf(decision: TaskDecision): TaskDecisionData {
  return {
    action: decision.action,
    exits: decision.exits ?? [],
    values: decision.values ?? {},
    note: decision.note ?? null,
    exception: decision.exception ?? null,
    decidedBy: FAKE_DECIDER,
    decidedAt: FAKE_DECIDED_AT,
  };
}

export function fakeTaskApi(seeds: readonly TaskData[] = []): FakeTaskApi {
  const store: TaskData[] = [...seeds];
  const failures = new Map<TaskOperation, ApiFailure>();
  const decisions: TaskDecision[] = [];
  const listings: TasksListing[] = [];
  let pageSize = DEFAULT_PAGE_SIZE;

  function failure(operation: TaskOperation): ApiFailure | undefined {
    const queued = failures.get(operation);
    failures.delete(operation);
    return queued;
  }

  function page(listing: TasksListing): Page<TaskData> {
    const all = store.filter((task) => matches({ task, listing }));
    const start = listing.cursor ? Number(listing.cursor) : 0;
    const end = start + pageSize;
    return {
      items: all.slice(start, end),
      nextCursor: end < all.length ? String(end) : null,
    };
  }

  function decide(decision: TaskDecision): ApiResult<DecisionReceipt> {
    const position = store.findIndex((task) => task.taskId === decision.taskId);
    const task = store[position];
    if (task === undefined) {
      return taskRefusal({ status: 404, code: 'not_found' });
    }
    if (task.state === 'blocked') {
      return taskRefusal({ status: 409, code: 'run_paused' });
    }
    if (task.state !== 'open') {
      return taskRefusal({ status: 409, code: 'task_closed' });
    }
    const decided = decisionOf(decision);
    const raised = task.exceptions.find(
      (exception) => exception.id === decision.exception,
    );
    if (decision.action === 'raise' && raised?.interrupting === false) {
      return succeeded({
        taskId: task.taskId,
        state: 'open',
        decision: decided,
      });
    }
    store[position] = { ...task, state: 'decided', decision: decided };
    return succeeded({
      taskId: task.taskId,
      state: 'decided',
      decision: decided,
    });
  }

  return {
    tasks: () => [...store],
    decisions,
    listings,
    failNext: (operation, refusal) => failures.set(operation, refusal),
    setPageSize: (size) => {
      pageSize = size;
    },
    add: (task) => {
      store.push(task);
    },
    listTasks: async (listing) => {
      listings.push(listing);
      return failure('listTasks') ?? succeeded(page(listing));
    },
    viewTask: async (on) => {
      const found = store.find((task) => task.taskId === on.taskId);
      const missing = taskRefusal({ status: 404, code: 'not_found' });
      return failure('viewTask') ?? (found ? succeeded(found) : missing);
    },
    decideTask: async (decision) => {
      decisions.push(decision);
      return failure('decideTask') ?? decide(decision);
    },
  };
}
