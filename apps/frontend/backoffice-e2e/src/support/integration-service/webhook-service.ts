import { join } from 'node:path';
import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';
import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isIntegrationCall } from '../panel-api-routes';
import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandler,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import { INBOUND_HANDLERS } from './inbound-service';
import {
  type StoredWebhook,
  WEBHOOK_WORLD_TIME,
  type WebhookWorld,
} from './webhook-world';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'integration',
    'openapi',
    'openapi.yaml',
  ),
  id: 'integration',
};

/** O código que o BFF devolve, com 502, quando o `integration` não responde (confirmado no código do BFF). */
const UNAVAILABLE_CODE = 'integration_unavailable';

const OK = 200;
const CREATED = 201;
const ACCEPTED = 202;
const NO_CONTENT = 204;
const BAD_REQUEST = 400;
const NOT_FOUND = 404;
const CONFLICT = 409;
const UNPROCESSABLE = 422;
const PRECONDITION_FAILED = 412;
const PRECONDITION_REQUIRED = 428;

const HANDLERS_WORLD_KEY = 'webhookId';
const DELIVERY_KEY = 'deliveryId';

type Handlers = ServiceHandlers<WebhookWorld>;
type Handler = ServiceHandler<WebhookWorld>;

/** Só `https://` é destino aceito no fake; o serviço real também libera `http://` no ambiente local, o que o teste não cobre. */
function isHttpsUrl(text: string): boolean {
  return /^https:\/\/[^\s]+$/.test(text);
}

function view(webhook: StoredWebhook): Record<string, unknown> {
  return {
    id: webhook.id,
    name: webhook.name,
    url: webhook.url,
    events: webhook.events,
    enabled: webhook.enabled,
    removalPending: webhook.removalPending,
    revision: webhook.revision,
    createdAt: webhook.createdAt,
    updatedAt: webhook.updatedAt,
  };
}

function requireIfMatch(
  request: ServiceRequest<WebhookWorld>,
  stored: StoredWebhook,
): void {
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
      message: 'A inscrição mudou depois da leitura.',
    });
  }
}

function findOrRefuse(request: ServiceRequest<WebhookWorld>): StoredWebhook {
  const stored = request.world.find(request.params[HANDLERS_WORLD_KEY] ?? '');
  if (stored === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'Webhook não encontrado.',
    });
  }
  return stored;
}

interface FieldsBody {
  readonly name: string;
  readonly url: string;
  readonly events: string[];
  readonly enabled: boolean;
}

function fieldsOf(body: unknown): FieldsBody {
  const value = body as Partial<FieldsBody> | undefined;
  if (
    value === undefined ||
    typeof value.name !== 'string' ||
    typeof value.url !== 'string' ||
    !Array.isArray(value.events)
  ) {
    throw new ServiceRefusal({
      status: BAD_REQUEST,
      code: 'invalid_input',
      message: 'Entrada inválida.',
    });
  }
  if (value.name.trim() === '' || value.events.length === 0) {
    throw new ServiceRefusal({
      status: BAD_REQUEST,
      code: 'invalid_input',
      message: 'Nome e eventos são obrigatórios.',
    });
  }
  if (!isHttpsUrl(value.url)) {
    throw new ServiceRefusal({
      status: UNPROCESSABLE,
      code: 'invalid_destination',
      message: 'Destino recusado.',
    });
  }
  return {
    name: value.name.trim(),
    url: value.url,
    events: value.events,
    enabled: value.enabled ?? true,
  };
}

const listWebhooks: Handler = (request) => ({
  status: OK,
  body: { items: request.world.all().map(view) },
});

const createWebhook: Handler = (request) => {
  const fields = fieldsOf(request.body);
  const id = request.world.nextWebhookId();
  const stored: StoredWebhook = {
    id,
    ...fields,
    events: fields.events as StoredWebhook['events'],
    removalPending: false,
    revision: 1,
    createdAt: WEBHOOK_WORLD_TIME,
    updatedAt: WEBHOOK_WORLD_TIME,
    secret: `whsec_e2e_${id}`,
  };
  request.world.add(stored);
  return {
    status: CREATED,
    body: { ...view(stored), secret: stored.secret },
  } satisfies ServiceAnswer;
};

const changeWebhook: Handler = (request) => {
  const stored = findOrRefuse(request);
  requireIfMatch(request, stored);
  if (stored.removalPending) {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'webhook_removal_pending',
      message: 'A remoção ainda não terminou.',
    });
  }
  const fields = fieldsOf(request.body);
  const updated: StoredWebhook = {
    ...stored,
    ...fields,
    events: fields.events as StoredWebhook['events'],
    revision: stored.revision + 1,
  };
  request.world.add(updated);
  return { status: OK, body: view(updated), revision: updated.revision };
};

const removeWebhook: Handler = (request) => {
  const stored = findOrRefuse(request);
  requireIfMatch(request, stored);
  request.world.remove(stored.id);
  return { status: NO_CONTENT };
};

const listDeliveries: Handler = (request) => {
  findOrRefuse(request);
  const items = request.world
    .deliveriesOf(request.params[HANDLERS_WORLD_KEY] ?? '')
    .map((delivery) => ({
      id: delivery.id,
      eventId: `evt-${delivery.id}`,
      eventType: delivery.eventType,
      state: delivery.state,
      attempts: delivery.attempts,
      ...(delivery.lastStatusCode === null
        ? {}
        : { lastStatusCode: delivery.lastStatusCode }),
      lastResponseSummary: delivery.lastResponseSummary,
      createdAt: delivery.createdAt,
    }));
  return { status: OK, body: { items } };
};

const redeliver: Handler = (request) => {
  findOrRefuse(request);
  const delivery = request.world.findDelivery(
    request.params[DELIVERY_KEY] ?? '',
  );
  if (delivery === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'Entrega inexistente.',
    });
  }
  if (delivery.state === 'pending' || delivery.state === 'in_progress') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'delivery_in_progress',
      message: 'A entrega ainda está em andamento.',
    });
  }
  return { status: ACCEPTED };
};

/** As chaves são `método caminho`, com o método em minúsculas, como o motor de contrato as monta. */
export const WEBHOOK_HANDLERS: Handlers = {
  'get /webhooks': listWebhooks,
  'post /webhooks': createWebhook,
  'patch /webhooks/{webhookId}': changeWebhook,
  'delete /webhooks/{webhookId}': removeWebhook,
  'get /webhooks/{webhookId}/deliveries': listDeliveries,
  'post /webhooks/{webhookId}/deliveries/{deliveryId}/redeliveries': redeliver,
};

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface WebhookServiceParams {
  readonly page: Page;
  readonly world: WebhookWorld;
  readonly admits?: (workspaceId: string) => boolean;
}

export type WebhookService = ServiceFake;

/** Liga o `integration` simulado às rotas `/panel-api/v1/workspaces/{id}/webhooks...`, conferidas contra o contrato. */
export function installWebhookService({
  page,
  world,
  admits,
}: WebhookServiceParams): Promise<WebhookService> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: { ...WEBHOOK_HANDLERS, ...INBOUND_HANDLERS },
    owns: isIntegrationCall,
    unavailableCode: UNAVAILABLE_CODE,
    admits,
  });
}
