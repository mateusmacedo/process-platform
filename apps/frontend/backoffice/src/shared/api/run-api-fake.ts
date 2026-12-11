import {
  type ApiFailure,
  type ApiResult,
  failed,
  kindOfStatus,
  succeeded,
} from './api-result';
import type { Page } from './board-contract';
import type {
  CardRunsListing,
  RunApi,
  RunIntervention,
  RunsListing,
} from './run-api';
import type { PendingKind, RunData, TimelineEntry } from './run-contract';

/** Quando as execuções do falso começaram e quando os pedidos foram feitos. */
export const FAKE_RUN_STARTED_AT = '2026-12-10T09:00:00.000Z';
export const FAKE_REQUESTED_AT = '2026-12-10T12:00:00.000Z';
const FAKE_REQUESTER = 'person-1';
const DEFAULT_PAGE_SIZE = 20;

type RunOperation = keyof RunApi;

/** O pedido de intervenção recebido, com o tipo dele. */
export interface ReceivedIntervention extends RunIntervention {
  readonly kind: PendingKind;
}

/** O serviço `run` simulado em memória, com as regras que a tela sente: ciclo de vida, pedido pendente e página. */
export interface FakeRunApi extends RunApi {
  readonly runs: () => readonly RunData[];
  readonly interventions: readonly ReceivedIntervention[];
  readonly listings: readonly RunsListing[];
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: RunOperation, failure: ApiFailure) => void;
  readonly setPageSize: (size: number) => void;
  /** Põe uma execução nova, ou troca a de mesmo `runId`, como se o motor tivesse andado. */
  readonly put: (run: RunData) => void;
  /** A linha do tempo da execução, do fato mais recente ao mais antigo. */
  readonly setTimeline: (
    runId: string,
    entries: readonly TimelineEntry[],
  ) => void;
}

/** Uma execução ativa, parada numa etapa que espera pessoa, com o que o teste não informar. */
export function fakeRun(overrides: Partial<RunData> = {}): RunData {
  const runId = overrides.runId ?? 'run-1';
  return {
    runId,
    cardId: 'card-1',
    boardId: 'board-1',
    processId: 'p-1',
    processVersion: 1,
    processName: 'Compras',
    bindingKey: 'compras',
    bindingVersion: 1,
    milestones: [],
    trigger: 'column',
    startedBy: 'person-1',
    startedAt: FAKE_RUN_STARTED_AT,
    lifecycle: 'active',
    activations: [
      {
        taskId: `${runId}.a-1`,
        step: 'step-1',
        stepName: 'Revisar contrato',
        waiting: 'person',
        milestone: null,
      },
    ],
    stepStates: null,
    data: null,
    pending: null,
    closing: null,
    ...overrides,
  };
}

/** Um fato da linha do tempo, com o que o teste não informar. */
export function fakeTimelineEntry(
  overrides: Partial<TimelineEntry> = {},
): TimelineEntry {
  return {
    eventId: 'event-1',
    type: 'run.started.v1',
    occurredAt: FAKE_RUN_STARTED_AT,
    actor: 'person-1',
    body: {},
    ...overrides,
  };
}

export interface RunRefusalParams {
  readonly status: number;
  readonly code: string;
}

/** Uma recusa do `run` com o `code` e o status dados. */
export function runRefusal({ status, code }: RunRefusalParams): ApiFailure {
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title: code, status },
  });
}

const NOT_FOUND = runRefusal({ status: 404, code: 'not_found' });

interface PagingParams<T> {
  readonly items: readonly T[];
  readonly cursor?: string;
  readonly size: number;
}

function pageOf<T>({ items, cursor, size }: PagingParams<T>): Page<T> {
  const start = cursor ? Number(cursor) : 0;
  const end = start + size;
  return {
    items: items.slice(start, end),
    nextCursor: end < items.length ? String(end) : null,
  };
}

/** O que cada pedido faz com a execução, ou por que ela o recusa. */
function intervened(run: RunData, kind: PendingKind): ApiResult<RunData> {
  const closed = run.lifecycle === 'closed' || run.lifecycle === 'cancelling';
  if (closed) {
    return runRefusal({ status: 409, code: 'run_closed' });
  }
  if (kind === 'pause' && run.lifecycle === 'paused') {
    return runRefusal({ status: 409, code: 'run_paused' });
  }
  if (kind === 'resume' && run.lifecycle !== 'paused') {
    return runRefusal({ status: 409, code: 'run_not_paused' });
  }
  const pending = {
    kind,
    requestedBy: FAKE_REQUESTER,
    reason: null,
    requestedAt: FAKE_REQUESTED_AT,
  };
  const lifecycle = kind === 'cancel' ? 'cancelling' : run.lifecycle;
  return succeeded({ ...run, lifecycle, pending });
}

export function fakeRunApi(seeds: readonly RunData[] = []): FakeRunApi {
  const store: RunData[] = [...seeds];
  const timelines = new Map<string, readonly TimelineEntry[]>();
  const failures = new Map<RunOperation, ApiFailure>();
  const interventions: ReceivedIntervention[] = [];
  const listings: RunsListing[] = [];
  let pageSize = DEFAULT_PAGE_SIZE;

  function failure(operation: RunOperation): ApiFailure | undefined {
    const queued = failures.get(operation);
    failures.delete(operation);
    return queued;
  }

  function put(run: RunData) {
    const position = store.findIndex((item) => item.runId === run.runId);
    if (position === -1) {
      store.push(run);
    } else {
      store[position] = run;
    }
  }

  function intervene(
    intervention: RunIntervention,
    kind: PendingKind,
  ): ApiResult<RunData> {
    interventions.push({ ...intervention, kind });
    const run = store.find((item) => item.runId === intervention.runId);
    if (run === undefined) {
      return NOT_FOUND;
    }
    const result = intervened(run, kind);
    if (result.ok) {
      put(result.value);
    }
    return result;
  }

  function cardRuns(listing: CardRunsListing): Page<RunData> {
    const items = store.filter((run) => run.cardId === listing.cardId);
    return pageOf({ items, cursor: listing.cursor, size: pageSize });
  }

  function runs(listing: RunsListing): Page<RunData> {
    const items = store.filter(
      (run) => !listing.state || run.lifecycle === listing.state,
    );
    return pageOf({ items, cursor: listing.cursor, size: pageSize });
  }

  return {
    runs: () => [...store],
    interventions,
    listings,
    failNext: (operation, refusal) => failures.set(operation, refusal),
    setPageSize: (size) => {
      pageSize = size;
    },
    put,
    setTimeline: (runId, entries) => timelines.set(runId, entries),
    listRuns: async (listing) => {
      listings.push(listing);
      return failure('listRuns') ?? succeeded(runs(listing));
    },
    listCardRuns: async (listing) =>
      failure('listCardRuns') ?? succeeded(cardRuns(listing)),
    viewRun: async (on) => {
      const found = store.find((run) => run.runId === on.runId);
      return failure('viewRun') ?? (found ? succeeded(found) : NOT_FOUND);
    },
    listTimeline: async (listing) => {
      const items = timelines.get(listing.runId) ?? [];
      const page = pageOf({ items, cursor: listing.cursor, size: pageSize });
      return failure('listTimeline') ?? succeeded(page);
    },
    cancelRun: async (intervention) =>
      failure('cancelRun') ?? intervene(intervention, 'cancel'),
    pauseRun: async (intervention) =>
      failure('pauseRun') ?? intervene(intervention, 'pause'),
    resumeRun: async (intervention) =>
      failure('resumeRun') ?? intervene(intervention, 'resume'),
  };
}
