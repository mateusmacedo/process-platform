import type { UnknownRecord } from '@/shared/process/stored-values';

/** O tipo do parceiro, como no BPMN: a empresa (`PartnerEntity`) ou o papel que uma empresa cumpre (`PartnerRole`). */
export type PartnerType = 'entity' | 'role';

export const PARTNER_TYPES: readonly PartnerType[] = ['entity', 'role'];

export const PARTNER_NAME_MAX_LENGTH = 80;
export const PARTNER_DESCRIPTION_MAX_LENGTH = 2_000;

/** Um parceiro do espaço de trabalho, com quem os processos conversam, no serviço `process`. */
export interface PartnerData {
  readonly partnerId: string;
  readonly workspaceId: string;
  readonly type: PartnerType;
  readonly name: string;
  readonly description: string | null;
  /** Os valores de extensão do BPMN: um objeto livre, que o painel não interpreta nem altera. */
  readonly extensionElements: UnknownRecord;
  readonly createdAt: string;
  readonly updatedAt: string;
  /** A revisão que a alteração e a remoção mandam no `If-Match`. */
  readonly revision: number;
}

/** Um processo cujas versões publicadas citam o parceiro em algum participante. */
export interface UsingProcess {
  readonly processId: string;
  readonly name: string;
  /** Os números das versões, em ordem crescente. */
  readonly versions: readonly number[];
}

/**
 * Um parceiro lido pelo id, com os processos que o usam.
 *
 * NOTE: a lista, a criação e a alteração não dizem o uso: a falta de `usedBy` nelas não quer dizer que ninguém o usa.
 */
export interface PartnerDetails extends PartnerData {
  readonly usedBy: readonly UsingProcess[];
}
