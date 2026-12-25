import {
  isCount,
  isFilledText,
  isPositiveInteger,
  isRecord,
  isTimestamp,
  knownOption,
  optionalText,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type { Page } from './board-contract';
import {
  PARTNER_TYPES,
  type PartnerData,
  type PartnerDetails,
  type UsingProcess,
} from './partner-contract';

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

function toVersionNumber(value: unknown): number | null {
  return isPositiveInteger(value) ? value : null;
}

function toUsingProcess(value: unknown): UsingProcess | null {
  if (!isRecord(value)) {
    return null;
  }
  const { processId, name } = value;
  const versions = listOf(value.versions, toVersionNumber);
  if (!isFilledText(processId) || !isFilledText(name) || versions === null) {
    return null;
  }
  return { processId, name, versions };
}

/** Lê o parceiro com os processos que o usam; `null` também quando o uso não veio, para a tela não dizer que não há. */
export function toPartnerDetails(value: unknown): PartnerDetails | null {
  const partner = toPartner(value);
  if (partner === null || !isRecord(value)) {
    return null;
  }
  const usedBy = listOf(value.usedBy, toUsingProcess);
  return usedBy === null ? null : { ...partner, usedBy };
}

/** Lê a lista `{ items }`: o serviço devolve todos os parceiros numa página só. */
export function toPartnerPage(value: unknown): Page<PartnerData> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toPartner);
  return items === null ? null : { items, nextCursor: null };
}
