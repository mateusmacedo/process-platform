import {
  isCount,
  isFilledText,
  isRecord,
  isTimestamp,
  knownOption,
  optionalText,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import type { Page } from './board-contract';
import {
  DELIVERY_STATES,
  type DeliveryState,
  WEBHOOK_EVENTS,
  type WebhookCreated,
  type WebhookData,
  type WebhookDelivery,
  type WebhookEventType,
} from './webhook-contract';

function eventOf(value: unknown): WebhookEventType | null {
  return knownOption({ value, options: WEBHOOK_EVENTS }) ?? null;
}

function stateOf(value: unknown): DeliveryState | undefined {
  return knownOption({ value, options: DELIVERY_STATES });
}

function isStatusCode(value: unknown): value is number | null {
  return value === null || (isCount(value) && value >= 100 && value <= 599);
}

/**
 * Lê a inscrição do corpo da resposta; `null` quando falta um campo do contrato ou um evento é desconhecido, para a
 * tela não mostrar uma inscrição que não entende.
 */
export function toWebhook(value: unknown): WebhookData | null {
  if (!isRecord(value)) {
    return null;
  }
  const { id, name, url, enabled, removalPending } = value;
  const { revision, createdAt, updatedAt } = value;
  const events = listOf(value.events, eventOf);
  if (
    !isFilledText(id) ||
    !isFilledText(name) ||
    !isFilledText(url) ||
    events === null ||
    typeof enabled !== 'boolean' ||
    typeof removalPending !== 'boolean' ||
    !isCount(revision) ||
    !isTimestamp(createdAt) ||
    !isTimestamp(updatedAt)
  ) {
    return null;
  }
  return {
    id,
    name,
    url,
    events,
    enabled,
    removalPending,
    revision,
    createdAt,
    updatedAt,
  };
}

/** Lê a resposta da criação: a inscrição e o segredo, quando o serviço o devolve. */
export function toWebhookCreated(value: unknown): WebhookCreated | null {
  const webhook = toWebhook(value);
  if (webhook === null || !isRecord(value)) {
    return null;
  }
  const secret = optionalText(value.secret) ?? null;
  return { webhook, secret };
}

/** Lê a lista `{ items }` de inscrições; a lista de inscrições não pagina, então `nextCursor` é sempre `null`. */
export function toWebhookList(value: unknown): readonly WebhookData[] | null {
  if (!isRecord(value)) {
    return null;
  }
  return listOf(value.items, toWebhook);
}

/** Lê uma entrega; `null` quando falta um campo do contrato ou o estado é desconhecido. */
export function toDelivery(value: unknown): WebhookDelivery | null {
  if (!isRecord(value)) {
    return null;
  }
  const state = stateOf(value.state);
  const { id, eventId, eventType, attempts, createdAt } = value;
  const lastStatusCode = value.lastStatusCode ?? null;
  if (
    state === undefined ||
    !isFilledText(id) ||
    !isFilledText(eventId) ||
    !isFilledText(eventType) ||
    !isCount(attempts) ||
    !isStatusCode(lastStatusCode) ||
    !isTimestamp(createdAt)
  ) {
    return null;
  }
  const nextAttemptAt = optionalText(value.nextAttemptAt) ?? null;
  return {
    id,
    eventId,
    eventType,
    state,
    attempts,
    lastStatusCode,
    lastResponseSummary: optionalText(value.lastResponseSummary) ?? null,
    nextAttemptAt,
    createdAt,
  };
}

/** Lê uma página de entregas; um `nextCursor` ausente é a última página. */
export function toDeliveryPage(value: unknown): Page<WebhookDelivery> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toDelivery);
  if (items === null) {
    return null;
  }
  const nextCursor = optionalText(value.nextCursor) ?? null;
  return { items, nextCursor };
}
