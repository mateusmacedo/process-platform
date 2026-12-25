import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandler,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import {
  INBOUND_LIMIT,
  INBOUND_WORLD_TIME,
  type InboundKindName,
  type InboundOperation,
  type StoredInbound,
} from './inbound-world';
import type { WebhookWorld } from './webhook-world';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const NOT_FOUND = 404;
const CONFLICT = 409;
const UNPROCESSABLE = 422;
const PRECONDITION_FAILED = 412;
const PRECONDITION_REQUIRED = 428;

const INTEGRATION_KEY = 'integrationId';
const DEFAULT_PAGE_SIZE = 20;
const KINDS: readonly InboundKindName[] = [
  'CREATE_CARD',
  'SIGNAL_RUN',
  'PUBLISH_SIGNAL',
  'PUBLISH_MESSAGE',
];

type InboundRequest = ServiceRequest<WebhookWorld>;
type InboundHandler = ServiceHandler<WebhookWorld>;

/** A recusa que o teste preparou para a operação, se houver; ela vale uma vez e sai da fila. */
function refuseIfAsked(
  request: InboundRequest,
  operation: InboundOperation,
): void {
  const refusal = request.world.inbound.takeRefusal(operation);
  if (refusal !== undefined) {
    throw new ServiceRefusal(refusal);
  }
}

/**
 * A integração como o serviço a devolve. `target` some fora de `CREATE_CARD` (o serviço não serializa o nulo), e o segredo
 * e o endereço do token só saem na criação.
 */
function view(stored: StoredInbound): Record<string, unknown> {
  return {
    id: stored.id,
    name: stored.name,
    kind: stored.kind,
    ...(stored.target === null ? {} : { target: stored.target }),
    enabled: stored.enabled,
    removalPending: stored.removalPending,
    clientId: `client-${stored.id}`,
    scope: `inbound/${stored.id}`,
    eventsPath: `/v1/inbound/${stored.id}/events`,
    revision: stored.revision,
    createdAt: stored.createdAt,
    updatedAt: stored.updatedAt,
  };
}

function invalid(message: string): ServiceRefusal {
  return new ServiceRefusal({
    status: UNPROCESSABLE,
    code: 'inbound_integration_invalid',
    message,
  });
}

function findOrRefuse(request: InboundRequest): StoredInbound {
  const stored = request.world.inbound.find(
    request.params[INTEGRATION_KEY] ?? '',
  );
  if (stored === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'Integração não encontrada.',
    });
  }
  return stored;
}

/** Sem `If-Match`, `428`; com revisão velha, `412`. Vale para a alteração e para a revogação. */
function requireIfMatch(request: InboundRequest, stored: StoredInbound): void {
  if (request.ifMatch === null) {
    throw new ServiceRefusal({
      status: PRECONDITION_REQUIRED,
      code: 'precondition_required',
      message: 'Falta o If-Match.',
    });
  }
  if (request.ifMatch !== stored.revision) {
    throw new ServiceRefusal({
      status: PRECONDITION_FAILED,
      code: 'precondition_failed',
      message: 'A integração mudou depois da leitura.',
    });
  }
}

interface CreationFields {
  readonly name: string;
  readonly kind: InboundKindName;
  readonly target: {
    readonly boardId: string;
    readonly columnId: string;
  } | null;
  readonly enabled: boolean;
}

const NO_TARGET = {
  SIGNAL_RUN: 'Sinal de execução não leva alvo.',
  PUBLISH_SIGNAL: 'Publicar sinal não aceita quadro nem coluna.',
  PUBLISH_MESSAGE: 'Publicar mensagem não aceita quadro nem coluna.',
} as const;

function isText(value: unknown): value is string {
  return typeof value === 'string' && value.trim() !== '';
}

/** O alvo é obrigatório em `CREATE_CARD` e proibido nos outros tipos, como o contrato diz. */
function creationOf(body: unknown): CreationFields {
  const value = (body ?? {}) as Record<string, unknown>;
  if (
    !isText(value.name) ||
    typeof value.kind !== 'string' ||
    !KINDS.includes(value.kind as InboundKindName)
  ) {
    throw invalid('Nome e tipo são obrigatórios.');
  }
  const kind = value.kind as InboundKindName;
  const target = value.target as
    | { boardId?: unknown; columnId?: unknown }
    | undefined;
  if (kind !== 'CREATE_CARD') {
    if (target !== undefined) {
      throw invalid(NO_TARGET[kind]);
    }
    return {
      name: value.name.trim(),
      kind,
      target: null,
      enabled: value.enabled !== false,
    };
  }
  if (!isText(target?.boardId) || !isText(target?.columnId)) {
    throw invalid('O cartão precisa de quadro e coluna.');
  }
  return {
    name: value.name.trim(),
    kind,
    target: { boardId: target.boardId, columnId: target.columnId },
    enabled: value.enabled !== false,
  };
}

const listIntegrations: InboundHandler = (request) => ({
  status: OK,
  body: { items: request.world.inbound.all().map(view) },
});

const createIntegration: InboundHandler = (request) => {
  refuseIfAsked(request, 'create');
  const fields = creationOf(request.body);
  if (request.world.inbound.all().length >= INBOUND_LIMIT) {
    throw new ServiceRefusal({
      status: UNPROCESSABLE,
      code: 'inbound_integration_limit_reached',
      message: 'Limite de integrações atingido.',
    });
  }
  const id = request.world.inbound.nextId();
  const stored: StoredInbound = {
    id,
    name: fields.name,
    kind: fields.kind,
    target: fields.target,
    enabled: fields.enabled,
    removalPending: false,
    revision: 1,
    createdAt: INBOUND_WORLD_TIME,
    updatedAt: INBOUND_WORLD_TIME,
    secret: `inbound_e2e_${id}`,
  };
  request.world.inbound.add(stored);
  return {
    status: CREATED,
    body: {
      ...view(stored),
      clientSecret: stored.secret,
      tokenUrl: `https://auth.exemplo.com/token/${id}`,
    },
  } satisfies ServiceAnswer;
};

const changeIntegration: InboundHandler = (request) => {
  refuseIfAsked(request, 'change');
  const stored = findOrRefuse(request);
  requireIfMatch(request, stored);
  if (stored.removalPending) {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'inbound_integration_removal_pending',
      message: 'A revogação ainda não terminou.',
    });
  }
  const value = (request.body ?? {}) as Record<string, unknown>;
  if (!isText(value.name) || typeof value.enabled !== 'boolean') {
    throw invalid('Nome e ligada são obrigatórios.');
  }
  const updated: StoredInbound = {
    ...stored,
    name: value.name.trim(),
    enabled: value.enabled,
    revision: stored.revision + 1,
    updatedAt: INBOUND_WORLD_TIME,
  };
  request.world.inbound.add(updated);
  return { status: OK, body: view(updated), revision: updated.revision };
};

const revokeIntegration: InboundHandler = (request) => {
  refuseIfAsked(request, 'revoke');
  const stored = findOrRefuse(request);
  requireIfMatch(request, stored);
  request.world.inbound.remove(stored.id);
  return { status: NO_CONTENT };
};

/** Página das recepções da mais recente; o cursor é o índice da próxima página, e `nextCursor` nulo acaba. */
const listReceptions: InboundHandler = (request) => {
  refuseIfAsked(request, 'receptions');
  const stored = findOrRefuse(request);
  const all = request.world.inbound.receptionsOf(stored.id);
  const offset = Number(request.query.get('cursor') ?? '0');
  const limit = Number(request.query.get('limit') ?? DEFAULT_PAGE_SIZE);
  const items = all.slice(offset, offset + limit);
  const next = offset + limit < all.length ? String(offset + limit) : null;
  return {
    status: OK,
    body: {
      items: items.map((reception) => ({
        receivedAt: reception.receivedAt,
        senderKey: reception.senderKey,
        outcome: reception.outcome,
        reason: reception.reason,
        kind: reception.kind,
        summary: reception.summary,
      })),
      nextCursor: next,
    },
  };
};

/** As chaves são `método caminho`, com o método em minúsculas, como o motor de contrato as monta. */
export const INBOUND_HANDLERS: ServiceHandlers<WebhookWorld> = {
  'get /inbound-integrations': listIntegrations,
  'post /inbound-integrations': createIntegration,
  'patch /inbound-integrations/{integrationId}': changeIntegration,
  'delete /inbound-integrations/{integrationId}': revokeIntegration,
  'get /inbound-integrations/{integrationId}/receptions': listReceptions,
};
