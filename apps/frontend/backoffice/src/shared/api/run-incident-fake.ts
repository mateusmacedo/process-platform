import { type ApiFailure, type ApiResult, succeeded } from './api-result';
import type { Page } from './board-contract';
import type { IncidentResolution, IncidentsListing } from './run-api';
import {
  FAKE_REQUESTED_AT,
  NOT_FOUND,
  pageOf,
  runRefusal,
} from './run-api-fake-rules';
import type { RunData } from './run-contract';
import {
  type IncidentData,
  incidentKeyOf,
  type ResolutionReceipt,
} from './run-incident-contract';

/** Quando os incidentes do falso foram abertos. */
export const FAKE_INCIDENT_OPENED_AT = '2026-12-12T08:00:00.000Z';

/** Um incidente aberto, de uma tarefa vencida, com o que o teste não informar. */
export function fakeIncident(
  overrides: Partial<IncidentData> = {},
): IncidentData {
  return {
    incidentId: 'inc-1',
    runId: 'run-1',
    activationId: 'token-1',
    step: 'step-1',
    stepName: 'Revisar contrato',
    cause: 'task-expired',
    state: 'open',
    openedAt: FAKE_INCIDENT_OPENED_AT,
    allowedResolutions: ['retry', 'skip', 'confirm', 'reassign'],
    choices: [],
    fields: [],
    initialValues: {},
    cardId: 'card-1',
    boardId: 'board-1',
    processId: 'p-1',
    processVersion: 1,
    ...overrides,
  };
}

/** O pedido de resolução recebido, aceito ou não. */
export type ReceivedResolution = IncidentResolution;

interface AcceptedResolution {
  readonly request: string;
  readonly receipt: ResolutionReceipt;
}

export interface FakeIncidentsParams {
  /** A execução do incidente, como o falso do `run` a guarda. */
  readonly findRun: (runId: string) => RunData | undefined;
  readonly pageSize: () => number;
}

export interface FakeIncidents {
  readonly all: () => readonly IncidentData[];
  readonly put: (incident: IncidentData) => void;
  readonly resolutions: readonly ReceivedResolution[];
  readonly list: (listing: IncidentsListing) => Page<IncidentData>;
  readonly resolve: (
    received: ReceivedResolution,
  ) => ApiResult<ResolutionReceipt>;
}

function requestOf(received: ReceivedResolution): string {
  const { kind, exit, values, assignee, note } = received;
  return JSON.stringify({ kind, exit, values, assignee, note });
}

function runRefusalOf(run: RunData): ApiFailure | null {
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    return runRefusal({ status: 409, code: 'run_closed' });
  }
  const pausing = run.pending?.kind === 'pause';
  if (run.lifecycle === 'paused' || pausing) {
    return runRefusal({ status: 409, code: 'run_paused' });
  }
  return null;
}

/** A etapa que escolhe pede, no `skip` e no `confirm`, uma das saídas dela; a instância pulada não leva saída. */
function missingExit(
  incident: IncidentData,
  received: ReceivedResolution,
): boolean {
  const skipsStep =
    received.kind === 'skip' && incident.repetition === undefined;
  const asksExit = skipsStep || received.kind === 'confirm';
  if (!asksExit || incident.choices.length === 0) {
    return false;
  }
  return !incident.choices.some((choice) => choice.id === received.exit);
}

function missingInput(
  incident: IncidentData,
  received: ReceivedResolution,
): boolean {
  if (missingExit(incident, received)) {
    return true;
  }
  if (received.kind === 'confirm') {
    return received.values === undefined;
  }
  return received.kind === 'reassign' && received.assignee === undefined;
}

/** Por que o serviço recusa a resolução; `null` quando ele a aceita. */
function refusalOf(
  incident: IncidentData,
  run: RunData,
  received: ReceivedResolution,
): ApiFailure | null {
  if (incident.state === 'resolved') {
    return runRefusal({ status: 409, code: 'incident_resolved' });
  }
  const refusal = runRefusalOf(run);
  if (refusal !== null) {
    return refusal;
  }
  if (!incident.allowedResolutions.includes(received.kind)) {
    return runRefusal({ status: 422, code: 'resolution_not_allowed' });
  }
  return missingInput(incident, received)
    ? runRefusal({ status: 400, code: 'invalid_input' })
    : null;
}

/**
 * Os incidentes do falso do `run`, com as regras que a tela sente: resolução repetida, resolução não permitida,
 * execução encerrada ou pausada, e a chave da intenção que devolve o mesmo recibo.
 */
export function fakeIncidents(params: FakeIncidentsParams): FakeIncidents {
  const store: IncidentData[] = [];
  const resolutions: ReceivedResolution[] = [];
  const accepted = new Map<string, AcceptedResolution>();

  function put(incident: IncidentData) {
    const position = store.findIndex(
      (item) => incidentKeyOf(item) === incidentKeyOf(incident),
    );
    if (position === -1) {
      store.push(incident);
    } else {
      store[position] = incident;
    }
  }

  function list(listing: IncidentsListing): Page<IncidentData> {
    const items = store.filter(
      (incident) => !listing.state || incident.state === listing.state,
    );
    return pageOf({
      items,
      cursor: listing.cursor,
      size: params.pageSize(),
    });
  }

  function resolve(received: ReceivedResolution): ApiResult<ResolutionReceipt> {
    resolutions.push(received);
    const run = params.findRun(received.runId);
    const incident = store.find(
      (item) =>
        item.incidentId === received.incidentId &&
        item.runId === received.runId,
    );
    if (run === undefined || incident === undefined) {
      return NOT_FOUND;
    }
    const request = requestOf(received);
    const earlier = accepted.get(received.idempotencyKey);
    if (earlier !== undefined) {
      return earlier.request === request
        ? succeeded(earlier.receipt)
        : runRefusal({ status: 409, code: 'idempotency_key_reused' });
    }
    const refusal = refusalOf(incident, run, received);
    if (refusal !== null) {
      return refusal;
    }
    const receipt = {
      incidentId: incident.incidentId,
      requestedAt: FAKE_REQUESTED_AT,
    };
    accepted.set(received.idempotencyKey, { request, receipt });
    put({ ...incident, state: 'resolved' });
    return succeeded(receipt);
  }

  return { all: () => [...store], put, resolutions, list, resolve };
}
