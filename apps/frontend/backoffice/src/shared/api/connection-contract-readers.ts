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
  CONNECTION_CAPACITY_MAX,
  CONNECTION_CAPACITY_MIN,
  CONNECTION_RATE_MAX,
  CONNECTION_RATE_MIN,
  CONNECTION_TYPES,
  type ConnectionData,
} from './connection-contract';

function isCapacity(value: unknown): value is number {
  return (
    typeof value === 'number' &&
    Number.isInteger(value) &&
    value >= CONNECTION_CAPACITY_MIN &&
    value <= CONNECTION_CAPACITY_MAX
  );
}

function isRatePerMinute(value: unknown): value is number {
  return (
    typeof value === 'number' &&
    Number.isInteger(value) &&
    value >= CONNECTION_RATE_MIN &&
    value <= CONNECTION_RATE_MAX
  );
}

function domainOf(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

/**
 * Lê a conexão do corpo da resposta; `null` quando falta um campo do contrato. O que o contrato não lista, como um
 * `secret` que o serviço nunca deveria mandar, fica de fora.
 */
export function toConnection(value: unknown): ConnectionData | null {
  if (!isRecord(value)) {
    return null;
  }
  const type = knownOption({ value: value.type, options: CONNECTION_TYPES });
  const { connectionId, workspaceId, name, destination } = value;
  const { capacity, ratePerMinute, secretConfigured } = value;
  const { createdAt, updatedAt, revision } = value;
  const allowedRecipientDomains = listOf(
    value.allowedRecipientDomains,
    domainOf,
  );
  if (
    type === undefined ||
    !isFilledText(connectionId) ||
    !isFilledText(workspaceId) ||
    !isFilledText(name) ||
    !isFilledText(destination) ||
    !isCapacity(capacity) ||
    !isRatePerMinute(ratePerMinute) ||
    allowedRecipientDomains === null ||
    typeof secretConfigured !== 'boolean' ||
    !isTimestamp(createdAt) ||
    !isTimestamp(updatedAt) ||
    !isCount(revision)
  ) {
    return null;
  }
  return {
    connectionId,
    workspaceId,
    name,
    type,
    destination,
    capacity,
    ratePerMinute,
    allowedRecipientDomains,
    idempotencyHeader: optionalText(value.idempotencyHeader) ?? null,
    authHeader: optionalText(value.authHeader) ?? null,
    secretConfigured,
    createdAt,
    updatedAt,
    revision,
  };
}

/** Lê a lista `{ items }`; um `nextCursor` ausente é a última página. */
export function toConnectionPage(value: unknown): Page<ConnectionData> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toConnection);
  if (items === null) {
    return null;
  }
  return { items, nextCursor: optionalText(value.nextCursor) ?? null };
}
