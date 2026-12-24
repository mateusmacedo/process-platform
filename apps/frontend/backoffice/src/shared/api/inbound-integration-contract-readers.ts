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
  INBOUND_KINDS,
  INBOUND_OUTCOMES,
  type InboundCreated,
  type InboundIntegrationData,
  type InboundKind,
  type InboundOutcome,
  type InboundReception,
  type InboundTarget,
} from './inbound-integration-contract';

function kindOf(value: unknown): InboundKind | undefined {
  return knownOption({ value, options: INBOUND_KINDS });
}

function outcomeOf(value: unknown): InboundOutcome | undefined {
  return knownOption({ value, options: INBOUND_OUTCOMES });
}

/**
 * Lê o alvo do corpo. Ausente fora de `CREATE_CARD` (o serviço o omite); em `CREATE_CARD` ele é obrigatório, e um alvo
 * incompleto devolve `undefined`, para a tela não mostrar uma integração que não entende.
 */
function targetOf(value: unknown): InboundTarget | null | undefined {
  if (!isRecord(value)) {
    return null;
  }
  const { boardId, columnId } = value;
  if (!isFilledText(boardId) || !isFilledText(columnId)) {
    return undefined;
  }
  return { boardId, columnId };
}

/**
 * Lê a integração do corpo; `null` quando falta um campo do contrato ou o tipo é desconhecido, ou quando uma
 * integração de cartão chega sem alvo.
 */
export function toInbound(value: unknown): InboundIntegrationData | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = kindOf(value.kind);
  const target = targetOf(value.target);
  const { id, name, enabled, removalPending, clientId, scope } = value;
  const { eventsPath, revision, createdAt, updatedAt } = value;
  if (
    kind === undefined ||
    target === undefined ||
    (kind === 'CREATE_CARD' && target === null) ||
    !isFilledText(id) ||
    !isFilledText(name) ||
    typeof enabled !== 'boolean' ||
    typeof removalPending !== 'boolean' ||
    !isFilledText(clientId) ||
    !isFilledText(scope) ||
    !isFilledText(eventsPath) ||
    !isCount(revision) ||
    !isTimestamp(createdAt) ||
    !isTimestamp(updatedAt)
  ) {
    return null;
  }
  return {
    id,
    name,
    kind,
    target,
    enabled,
    removalPending,
    clientId,
    scope,
    eventsPath,
    revision,
    createdAt,
    updatedAt,
  };
}

/** Lê a resposta da criação: a integração, e o segredo e o endereço do token quando o serviço os devolve. */
export function toInboundCreated(value: unknown): InboundCreated | null {
  const integration = toInbound(value);
  if (integration === null || !isRecord(value)) {
    return null;
  }
  return {
    integration,
    clientSecret: optionalText(value.clientSecret) ?? null,
    tokenUrl: optionalText(value.tokenUrl) ?? null,
  };
}

/** Lê a lista `{ items }` de integrações; a lista não pagina, então `nextCursor` nunca vem. */
export function toInboundList(
  value: unknown,
): readonly InboundIntegrationData[] | null {
  if (!isRecord(value)) {
    return null;
  }
  return listOf(value.items, toInbound);
}

/**
 * Lê uma recepção. `senderKey` é obrigatório no contrato; `reason`, `kind` e `summary` chegam como `null` explícito
 * quando o serviço não tem o que mostrar. Um `outcome` desconhecido ou um remetente ausente recusa a recepção inteira.
 */
export function toReception(value: unknown): InboundReception | null {
  if (!isRecord(value)) {
    return null;
  }
  const outcome = outcomeOf(value.outcome);
  const senderKey = optionalText(value.senderKey);
  const { receivedAt } = value;
  if (
    outcome === undefined ||
    senderKey === undefined ||
    !isTimestamp(receivedAt)
  ) {
    return null;
  }
  return {
    receivedAt,
    senderKey,
    outcome,
    reason: optionalText(value.reason) ?? null,
    kind: optionalText(value.kind) ?? null,
    summary: optionalText(value.summary) ?? null,
  };
}

/** Lê uma página de recepções, da mais recente; `nextCursor` nulo ou ausente é a última página. */
export function toReceptionPage(value: unknown): Page<InboundReception> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toReception);
  if (items === null) {
    return null;
  }
  return { items, nextCursor: optionalText(value.nextCursor) ?? null };
}
