import {
  type ApiFailure,
  type ApiResult,
  failed,
  kindOfStatus,
  succeeded,
} from './api-result';
import type {
  ConnectionApi,
  ConnectionChange,
  ConnectionCreation,
  ConnectionRemoval,
} from './connection-api';
import type { ConnectionData } from './connection-contract';
import type { ProblemField } from './problem';

/** Quando as conexões do falso foram criadas e alteradas. */
export const FAKE_CONNECTION_TIME = '2026-12-13T12:00:00.000Z';

type ConnectionOperation = keyof ConnectionApi;

/**
 * O serviço `process` simulado só nas conexões, em memória: nome único por espaço, revisão conferida no `If-Match`,
 * conexão em uso que não sai e segredo que o falso recebe e nunca devolve.
 */
export interface FakeConnectionApi extends ConnectionApi {
  /** As conexões guardadas, na ordem em que entraram. */
  readonly connections: () => readonly ConnectionData[];
  /** As criações recebidas, como chegaram, na ordem. */
  readonly creations: readonly ConnectionCreation[];
  /** As alterações recebidas, como chegaram, na ordem. */
  readonly changes: readonly ConnectionChange[];
  /** As remoções recebidas, como chegaram, na ordem. */
  readonly removals: readonly ConnectionRemoval[];
  /** O segredo que o falso guarda de cada conexão, só para o teste conferir que ele chegou ao serviço. */
  readonly secrets: () => ReadonlyMap<string, string>;
  /** Põe o segredo guardado de uma conexão do começo, como se já tivesse sido configurado. */
  readonly setSecret: (connectionId: string, value: string) => void;
  /** A conexão passa a ser usada por uma versão publicada: a remoção volta `409 connection_in_use`. */
  readonly markInUse: (connectionId: string) => void;
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (
    operation: ConnectionOperation,
    failure: ApiFailure,
  ) => void;
}

export interface ConnectionRefusalParams {
  readonly status: number;
  readonly code: string;
  /** O texto em PT-BR que o serviço manda; sem ele, o próprio `code`. */
  readonly message?: string;
  readonly fields?: readonly ProblemField[];
}

/** Uma recusa do `process` com o status e o `code` dados e, quando houver, os campos recusados. */
export function connectionRefusal(params: ConnectionRefusalParams): ApiFailure {
  const { status, code, message, fields } = params;
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: {
      type: code,
      title: message ?? code,
      status,
      ...(fields === undefined ? {} : { fields }),
    },
  });
}

/** Uma conexão HTTP do espaço do teste, com os campos trocados pelos de `overrides`. */
export function fakeConnection(
  overrides: Partial<ConnectionData> = {},
): ConnectionData {
  return {
    connectionId: 'conn-1',
    workspaceId: 'w-1',
    name: 'API de pedidos',
    type: 'http',
    destination: 'https://api.exemplo.com',
    capacity: 5,
    ratePerMinute: 60,
    allowedRecipientDomains: [],
    idempotencyHeader: null,
    authHeader: null,
    secretConfigured: false,
    createdAt: FAKE_CONNECTION_TIME,
    updatedAt: FAKE_CONNECTION_TIME,
    revision: 1,
    ...overrides,
  };
}

function blankToNull(value: string | undefined): string | null {
  const trimmed = value?.trim() ?? '';
  return trimmed === '' ? null : trimmed;
}

interface HeaderChange {
  /** O que o pedido trouxe: ausente mantém, texto vazio limpa. */
  readonly requested: string | undefined;
  readonly current: string | null;
}

function headerAfterChange({
  requested,
  current,
}: HeaderChange): string | null {
  return requested === undefined ? current : blankToNull(requested);
}

const PAIRING_MESSAGE =
  'O cabeçalho do segredo e o segredo andam juntos: informe os dois ou nenhum.';

interface Pairing {
  readonly authHeader: string | null;
  readonly secretConfigured: boolean;
}

/** O serviço recusa o cabeçalho do segredo sem segredo e o segredo sem o cabeçalho, sem listar `fields`. */
function pairingRefusal({
  authHeader,
  secretConfigured,
}: Pairing): ApiFailure | undefined {
  if ((authHeader !== null) === secretConfigured) {
    return undefined;
  }
  return connectionRefusal({
    status: 400,
    code: 'invalid_input',
    message: PAIRING_MESSAGE,
  });
}

interface NameCheck {
  readonly workspaceId: string;
  readonly name: string;
  /** A conexão que está sendo alterada, que não conta como outra com o mesmo nome. */
  readonly own?: string;
}

export function fakeConnectionApi(
  seeds: readonly ConnectionData[] = [],
): FakeConnectionApi {
  const store = new Map<string, ConnectionData>();
  for (const seed of seeds) {
    store.set(seed.connectionId, seed);
  }
  const secrets = new Map<string, string>();
  const inUse = new Set<string>();
  const failures = new Map<ConnectionOperation, ApiFailure>();
  const creations: ConnectionCreation[] = [];
  const changes: ConnectionChange[] = [];
  const removals: ConnectionRemoval[] = [];
  let nextId = seeds.length + 1;

  function failure(operation: ConnectionOperation): ApiFailure | undefined {
    const queued = failures.get(operation);
    failures.delete(operation);
    return queued;
  }

  function nameTaken({ workspaceId, name, own }: NameCheck): boolean {
    return [...store.values()].some(
      (existing) =>
        existing.workspaceId === workspaceId &&
        existing.name === name &&
        existing.connectionId !== own,
    );
  }

  function create(creation: ConnectionCreation): ApiResult<ConnectionData> {
    if (nameTaken({ workspaceId: creation.workspaceId, name: creation.name })) {
      return connectionRefusal({ status: 409, code: 'connection_name_taken' });
    }
    const secret = creation.secret ?? '';
    const authHeader = blankToNull(creation.authHeader);
    const unpaired = pairingRefusal({
      authHeader,
      secretConfigured: secret !== '',
    });
    if (unpaired !== undefined) {
      return unpaired;
    }
    const connectionId = `conn-${nextId}`;
    nextId += 1;
    const created = fakeConnection({
      connectionId,
      workspaceId: creation.workspaceId,
      name: creation.name,
      type: creation.type,
      destination: creation.destination,
      capacity: creation.capacity,
      ratePerMinute: creation.ratePerMinute,
      allowedRecipientDomains: creation.allowedRecipientDomains ?? [],
      idempotencyHeader: blankToNull(creation.idempotencyHeader),
      authHeader,
      secretConfigured: secret !== '',
    });
    if (secret !== '') {
      secrets.set(connectionId, secret);
    }
    store.set(connectionId, created);
    return succeeded(created);
  }

  function change(request: ConnectionChange): ApiResult<ConnectionData> {
    const current = store.get(request.connectionId);
    if (current === undefined) {
      return connectionRefusal({ status: 404, code: 'connection_not_found' });
    }
    if (request.revision !== current.revision) {
      return connectionRefusal({ status: 412, code: 'precondition_failed' });
    }
    const own = current.connectionId;
    if (
      nameTaken({ workspaceId: current.workspaceId, name: request.name, own })
    ) {
      return connectionRefusal({ status: 409, code: 'connection_name_taken' });
    }
    const authHeader = headerAfterChange({
      requested: request.authHeader,
      current: current.authHeader,
    });
    const secretConfigured =
      request.secret === undefined
        ? current.secretConfigured
        : request.secret !== '';
    const unpaired = pairingRefusal({ authHeader, secretConfigured });
    if (unpaired !== undefined) {
      return unpaired;
    }
    if (request.secret === '') {
      secrets.delete(current.connectionId);
    } else if (request.secret !== undefined) {
      secrets.set(current.connectionId, request.secret);
    }
    const next: ConnectionData = {
      ...current,
      name: request.name,
      destination: request.destination,
      capacity: request.capacity,
      ratePerMinute: request.ratePerMinute,
      allowedRecipientDomains:
        request.allowedRecipientDomains ?? current.allowedRecipientDomains,
      idempotencyHeader: headerAfterChange({
        requested: request.idempotencyHeader,
        current: current.idempotencyHeader,
      }),
      authHeader,
      secretConfigured,
      revision: current.revision + 1,
    };
    store.set(next.connectionId, next);
    return succeeded(next);
  }

  function remove(request: ConnectionRemoval): ApiResult<void> {
    const current = store.get(request.connectionId);
    if (current === undefined) {
      return connectionRefusal({ status: 404, code: 'connection_not_found' });
    }
    if (request.revision !== current.revision) {
      return connectionRefusal({ status: 412, code: 'precondition_failed' });
    }
    if (inUse.has(request.connectionId)) {
      return connectionRefusal({ status: 409, code: 'connection_in_use' });
    }
    store.delete(request.connectionId);
    secrets.delete(request.connectionId);
    return succeeded(undefined);
  }

  return {
    connections: () => [...store.values()],
    creations,
    changes,
    removals,
    secrets: () => secrets,
    setSecret: (connectionId, value) => secrets.set(connectionId, value),
    markInUse: (connectionId) => inUse.add(connectionId),
    failNext: (operation, refusal) => failures.set(operation, refusal),
    listConnections: async ({ workspaceId }) =>
      failure('listConnections') ??
      succeeded({
        items: [...store.values()].filter(
          (connection) => connection.workspaceId === workspaceId,
        ),
        nextCursor: null,
      }),
    createConnection: async (creation) => {
      creations.push(creation);
      return failure('createConnection') ?? create(creation);
    },
    changeConnection: async (request) => {
      changes.push(request);
      return failure('changeConnection') ?? change(request);
    },
    removeConnection: async (request) => {
      removals.push(request);
      return failure('removeConnection') ?? remove(request);
    },
  };
}
