import { type ApiFailure, type ApiResult, succeeded } from './api-result';
import type { Page } from './board-contract';
import type { BindingStarts } from './board-starts-contract';
import { type FakeAdHoc, fakeAdHoc } from './run-ad-hoc-fake';
import type {
  CardRunsListing,
  ChildrenListing,
  RunApi,
  RunIntervention,
  RunMessage,
  RunSignal,
  RunsListing,
} from './run-api';
import {
  type AcceptedSignal,
  FAKE_REQUESTED_AT,
  intervened,
  messageRefusal,
  NOT_FOUND,
  pageOf,
  runRefusal,
  signalRefusal,
} from './run-api-fake-rules';
import type {
  PendingKind,
  RunActivation,
  RunData,
  SignalReceipt,
  TimelineEntry,
} from './run-contract';
import type { IncidentData } from './run-incident-contract';
import { fakeIncidents, type ReceivedResolution } from './run-incident-fake';
import type {
  MessageReceipt,
  RunMessageSubscription,
} from './run-messages-contract';

/** Quando as execuções do falso começaram e quando vence o temporizador delas. */
export const FAKE_RUN_STARTED_AT = '2026-12-10T09:00:00.000Z';
export const FAKE_TIMER_DUE_AT = '2026-12-11T09:00:00.000Z';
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
  /** Os sinais recebidos, aceitos ou não, na ordem em que chegaram. */
  readonly signals: readonly RunSignal[];
  /** As mensagens recebidas, aceitas ou não, na ordem em que chegaram. */
  readonly messages: readonly RunMessage[];
  /** Os pedidos de atividade avulsa recebidos, aceitos ou não, na ordem em que chegaram. */
  readonly adHoc: Pick<FakeAdHoc, 'openings' | 'cancellations'>;
  readonly listings: readonly RunsListing[];
  /** Os incidentes em memória, abertos e resolvidos. */
  readonly incidents: () => readonly IncidentData[];
  /** Põe um incidente novo, ou troca o de mesmo `incidentId` na mesma execução. */
  readonly putIncident: (incident: IncidentData) => void;
  /** Os pedidos de resolução recebidos, aceitos ou não, na ordem em que chegaram. */
  readonly resolutions: readonly ReceivedResolution[];
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: RunOperation, failure: ApiFailure) => void;
  readonly setPageSize: (size: number) => void;
  /** O que o serviço tem inscrito para os vínculos do quadro. */
  readonly setBoardStarts: (items: readonly BindingStarts[]) => void;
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
        activationId: 'token-1',
        taskId: `${runId}.a-1`,
        step: 'step-1',
        stepName: 'Revisar contrato',
        waiting: 'person',
        milestone: null,
      },
    ],
    signalSubscriptions: [],
    messageSubscriptions: [],
    correlationKeys: [],
    stepStates: null,
    data: null,
    pending: null,
    closing: null,
    parentRunId: null,
    parentActivationId: null,
    ...overrides,
  };
}

/** A etapa de temporizador em curso: sem tarefa e com o vencimento, com o que o teste não informar. */
export function fakeTimerActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-2',
    taskId: null,
    step: 'timer-1',
    stepName: 'Esperar a resposta',
    waiting: 'time',
    milestone: null,
    dueAt: FAKE_TIMER_DUE_AT,
    ...overrides,
  };
}

export const FAKE_SIGNAL_EVENT = 'pagamento-confirmado';

/** A etapa que espera um sinal: sem tarefa, esperando o evento `FAKE_SIGNAL_EVENT`, com o que o teste não informar. */
export function fakeSignalActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-3',
    taskId: null,
    step: 'signal-1',
    stepName: 'Aguardar o pagamento',
    waiting: 'signal',
    milestone: null,
    eventName: FAKE_SIGNAL_EVENT,
    ...overrides,
  };
}

export const FAKE_MESSAGE = 'pedido.recebido';

/** A tarefa de recebimento em curso: sem tarefa de pessoa, esperando a mensagem `FAKE_MESSAGE`. */
export function fakeMessageActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-4',
    taskId: null,
    step: 'message-1',
    stepName: 'Receber o pedido',
    waiting: 'message',
    milestone: null,
    ...overrides,
  };
}

/** A espera da mensagem pela etapa de `fakeMessageActivation`, com o que o teste não informar. */
export function fakeMessageSubscription(
  overrides: Partial<RunMessageSubscription> = {},
): RunMessageSubscription {
  return {
    activationId: 'token-4',
    step: 'message-1',
    stepName: 'Receber o pedido',
    messageName: FAKE_MESSAGE,
    exception: null,
    ...overrides,
  };
}

/** A etapa parada num incidente: sem tarefa, esperando uma pessoa resolver `inc-1`, com o que o teste não informar. */
export function fakeIncidentActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-1',
    taskId: null,
    step: 'step-1',
    stepName: 'Revisar contrato',
    waiting: 'incident',
    milestone: null,
    incidentId: 'inc-1',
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

export function fakeRunApi(seeds: readonly RunData[] = []): FakeRunApi {
  const store: RunData[] = [...seeds];
  const timelines = new Map<string, readonly TimelineEntry[]>();
  const failures = new Map<RunOperation, ApiFailure>();
  const interventions: ReceivedIntervention[] = [];
  const signals: RunSignal[] = [];
  const messages: RunMessage[] = [];
  const acceptedSignals = new Map<string, AcceptedSignal>();
  const listings: RunsListing[] = [];
  let pageSize = DEFAULT_PAGE_SIZE;
  let boardStarts: readonly BindingStarts[] = [];
  const findRun = (runId: string) => store.find((run) => run.runId === runId);
  const adHoc = fakeAdHoc(findRun);
  const incidents = fakeIncidents({
    findRun,
    pageSize: () => pageSize,
  });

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

  function signal(received: RunSignal): ApiResult<SignalReceipt> {
    const run = store.find((item) => item.runId === received.runId);
    if (run === undefined) {
      return NOT_FOUND;
    }
    const request = `${received.activationId}|${received.eventName}`;
    const earlier = acceptedSignals.get(received.idempotencyKey);
    if (earlier !== undefined) {
      return earlier.request === request
        ? succeeded(earlier.receipt)
        : runRefusal({ status: 409, code: 'idempotency_key_reused' });
    }
    const refusal = signalRefusal(run, received);
    if (refusal !== null) {
      return refusal;
    }
    const receipt = {
      activationId: received.activationId,
      eventName: received.eventName,
      receivedAt: FAKE_REQUESTED_AT,
    };
    acceptedSignals.set(received.idempotencyKey, { request, receipt });
    return succeeded(receipt);
  }

  function message(received: RunMessage): ApiResult<MessageReceipt> {
    const run = store.find((item) => item.runId === received.runId);
    if (run === undefined) {
      return NOT_FOUND;
    }
    const { activationId, messageName } = received;
    return (
      messageRefusal(run, received) ??
      succeeded({ activationId, messageName, receivedAt: FAKE_REQUESTED_AT })
    );
  }

  function cardRuns(listing: CardRunsListing): Page<RunData> {
    const items = store.filter((run) => run.cardId === listing.cardId);
    return pageOf({ items, cursor: listing.cursor, size: pageSize });
  }

  function childrenOf(listing: ChildrenListing): Page<RunData> {
    const items = store.filter((run) => run.parentRunId === listing.runId);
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
    signals,
    messages,
    adHoc,
    listings,
    incidents: incidents.all,
    putIncident: incidents.put,
    resolutions: incidents.resolutions,
    failNext: (operation, refusal) => failures.set(operation, refusal),
    setPageSize: (size) => {
      pageSize = size;
    },
    setBoardStarts: (items) => {
      boardStarts = items;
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
    listChildren: async (listing) =>
      failure('listChildren') ?? succeeded(childrenOf(listing)),
    listTimeline: async (listing) => {
      const items = timelines.get(listing.runId) ?? [];
      const page = pageOf({ items, cursor: listing.cursor, size: pageSize });
      return failure('listTimeline') ?? succeeded(page);
    },
    listBoardStarts: async () =>
      failure('listBoardStarts') ?? succeeded(boardStarts),
    cancelRun: async (intervention) =>
      failure('cancelRun') ?? intervene(intervention, 'cancel'),
    pauseRun: async (intervention) =>
      failure('pauseRun') ?? intervene(intervention, 'pause'),
    resumeRun: async (intervention) =>
      failure('resumeRun') ?? intervene(intervention, 'resume'),
    sendSignal: async (received) => {
      signals.push(received);
      return failure('sendSignal') ?? signal(received);
    },
    sendMessage: async (received) => {
      messages.push(received);
      return failure('sendMessage') ?? message(received);
    },
    openAdHoc: async (activity) => failure('openAdHoc') ?? adHoc.open(activity),
    cancelAdHoc: async (cancellation) =>
      failure('cancelAdHoc') ?? adHoc.cancel(cancellation),
    listIncidents: async (listing) =>
      failure('listIncidents') ?? succeeded(incidents.list(listing)),
    resolveIncident: async (received) =>
      failure('resolveIncident') ?? incidents.resolve(received),
  };
}
