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
import { PARTNER_TYPES, type PartnerData } from './partner-contract';

/** Lê o parceiro do corpo da resposta; `null` quando falta um campo do contrato. */
export function toPartner(value: unknown): PartnerData | null {
  if (!isRecord(value)) {
    return null;
  }
  const { partnerId, workspaceId, name, extensionElements } = value;
  const { createdAt, updatedAt, revision } = value;
  const type = knownOption({ value: value.type, options: PARTNER_TYPES });
  if (
    type === undefined ||
    !isFilledText(partnerId) ||
    !isFilledText(workspaceId) ||
    !isFilledText(name) ||
    !isRecord(extensionElements) ||
    !isTimestamp(createdAt) ||
    !isTimestamp(updatedAt) ||
    !isCount(revision)
  ) {
    return null;
  }
  return {
    partnerId,
    workspaceId,
    type,
    name,
    description: optionalText(value.description) ?? null,
    extensionElements,
    createdAt,
    updatedAt,
    revision,
  };
}

/** Lê a lista `{ items }`: o serviço devolve todos os parceiros numa página só. */
export function toPartnerPage(value: unknown): Page<PartnerData> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toPartner);
  return items === null ? null : { items, nextCursor: null };
}
