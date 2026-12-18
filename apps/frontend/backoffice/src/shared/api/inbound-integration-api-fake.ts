import {
  type ApiErrorKind,
  type ApiFailure,
  type ApiResult,
  failed,
  succeeded,
} from './api-result';
import type { Page } from './board-contract';
import type { InboundIntegrationApi } from './inbound-integration-api';
import type {
  InboundIntegrationData,
  InboundReception,
} from './inbound-integration-contract';
import type { InboundErrorCode } from './inbound-integration-errors';
import { INBOUND_INTEGRATION_LIMIT } from './inbound-integration-errors';
import type { Problem, ProblemField } from './problem';

/** Quando as integrações do falso foram criadas e alteradas. */
export const FAKE_INBOUND_TIME = '2026-12-18T12:00:00.000Z';

type InboundOperation = keyof InboundIntegrationApi;

/** O código e o status de uma falha que o falso devolve no lugar da resposta. */
export interface FakeInboundFailure {
  /** Sem código, a falha é só o status, como um 500 sem corpo de problema. */
  readonly code?: InboundErrorCode;
  readonly status: number;
  /** Os campos que o serviço listou como recusados, como faz com a entrada inválida. */
  readonly fields?: readonly ProblemField[];
}

/**
 * O serviço `integration` simulado só nas integrações de entrada, em memória: revisão conferida, o segredo sai só na
 * criação, o limite de integrações e as recepções são as que o teste põe.
 */
export interface FakeInboundApi extends InboundIntegrationApi {
  /** As integrações guardadas, na ordem em que entraram. */
  readonly integrations: () => readonly InboundIntegrationData[];
  /** Os segredos que o falso entregou na criação, por id, para o teste conferir que a tela não os repete. */
  readonly secrets: () => ReadonlyMap<string, string>;
  /** Põe as recepções de uma integração, da mais recente, em páginas; o cursor de cada página é o índice dela. */
  readonly setReceptionPages: (
    integrationId: string,
    pages: readonly (readonly InboundReception[])[],
  ) => void;
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (
    operation: InboundOperation,
    failure: FakeInboundFailure,
  ) => void;
}

function problemOf({
  code,
  status,
  fields,
}: FakeInboundFailure): Problem | undefined {
  return code === undefined
    ? undefined
    : { type: code, title: code, status, fields };
}

function kindOf(status: number): ApiErrorKind {
  if (status === 409 || status === 412) {
    return 'conflict';
  }
  if (status === 404) {
    return 'not-found';
  }
  if (status === 400 || status === 422) {
    return 'invalid';
  }
  return status >= 500 ? 'server' : 'unexpected';
}

/** Cria o falso com as integrações que o teste precisa, em memória e de uso único por teste. */
export function createFakeInboundApi(
  seed: readonly InboundIntegrationData[] = [],
): FakeInboundApi {
  const store = new Map<string, InboundIntegrationData>(
    seed.map((item) => [item.id, item]),
  );
  const secrets = new Map<string, string>();
  const receptionPages = new Map<string, InboundReception[][]>();
  const failures = new Map<InboundOperation, FakeInboundFailure>();
  let sequence = 0;

  function queued(operation: InboundOperation): ApiFailure | undefined {
    const failure = failures.get(operation);
    failures.delete(operation);
    return failure === undefined
      ? undefined
      : failed({
          kind: kindOf(failure.status),
          status: failure.status,
          problem: problemOf(failure),
        });
  }

  function refuse(code: InboundErrorCode, status: number): ApiFailure {
    return failed({
      kind: kindOf(status),
      status,
      problem: problemOf({ code, status }),
    });
  }

  function revise(
    current: InboundIntegrationData,
    patch: Partial<InboundIntegrationData>,
  ): InboundIntegrationData {
    return {
      ...current,
      ...patch,
      revision: current.revision + 1,
      updatedAt: FAKE_INBOUND_TIME,
    };
  }

  function nextId(): string {
    sequence += 1;
    return `inbound-${sequence}`;
  }

  const api: FakeInboundApi = {
    integrations: () => [...store.values()],
    secrets: () => secrets,
    setReceptionPages: (integrationId, pages) => {
      receptionPages.set(
        integrationId,
        pages.map((page) => [...page]),
      );
    },
    failNext: (operation, failure) => {
      failures.set(operation, failure);
    },
    listIntegrations: async () => {
      const refused = queued('listIntegrations');
      return refused ?? succeeded([...store.values()]);
    },
    createIntegration: async (creation) => {
      const refused = queued('createIntegration');
      if (refused) {
        return refused;
      }
      if (store.size >= INBOUND_INTEGRATION_LIMIT) {
        return refuse('inbound_integration_limit_reached', 422);
      }
      const id = nextId();
      const secret = `inbound-secret-${id}`;
      secrets.set(id, secret);
      const integration: InboundIntegrationData = {
        id,
        name: creation.name,
        kind: creation.kind,
        target: creation.kind === 'CREATE_CARD' ? creation.target : null,
        enabled: creation.enabled,
        removalPending: false,
        clientId: `client-${id}`,
        scope: `inbound/${id}`,
        eventsPath: `/v1/inbound/${id}/events`,
        revision: 1,
        createdAt: FAKE_INBOUND_TIME,
        updatedAt: FAKE_INBOUND_TIME,
      };
      store.set(id, integration);
      return succeeded({
        integration,
        clientSecret: secret,
        tokenUrl: `https://auth.example.test/token/${id}`,
      });
    },
    changeIntegration: async (change) => {
      const refused = queued('changeIntegration');
      if (refused) {
        return refused;
      }
      const current = store.get(change.integrationId);
      if (current === undefined) {
        return refuse('not_found', 404);
      }
      if (current.removalPending) {
        return refuse('inbound_integration_removal_pending', 409);
      }
      if (change.revision !== current.revision) {
        return refuse('precondition_failed', 412);
      }
      const updated = revise(current, {
        name: change.name,
        enabled: change.enabled,
      });
      store.set(current.id, updated);
      return succeeded(updated);
    },
    revokeIntegration: async (revocation) => {
      const refused = queued('revokeIntegration');
      if (refused) {
        return refused;
      }
      const current = store.get(revocation.integrationId);
      if (current === undefined) {
        return refuse('not_found', 404);
      }
      if (revocation.revision !== current.revision) {
        return refuse('precondition_failed', 412);
      }
      store.delete(current.id);
      return succeeded(undefined);
    },
    listReceptions: async (listing) => {
      const refused = queued('listReceptions');
      if (refused) {
        return refused;
      }
      const pages = receptionPages.get(listing.integrationId) ?? [[]];
      const index = Number(listing.cursor ?? '0');
      const page: Page<InboundReception> = {
        items: pages[index] ?? [],
        nextCursor: pages[index + 1] === undefined ? null : String(index + 1),
      };
      return succeeded(page) as ApiResult<Page<InboundReception>>;
    },
  };
  return api;
}
