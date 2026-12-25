import { notFound } from '../service-refusal';
import { FIXED_TIME, type JsonObject } from './records';
import { sameName } from './stored';

export type PartnerType = 'entity' | 'role';

/** O que quem administra o espaço diz de um parceiro: a empresa (`entity`) ou o papel (`role`). */
export interface PartnerFields {
  readonly type: PartnerType;
  readonly name: string;
  readonly description: string | null;
  readonly extensionElements: JsonObject;
}

/** Um parceiro como o `process` o devolve. */
export interface StoredPartner extends PartnerFields {
  readonly partnerId: string;
  readonly workspaceId: string;
  readonly createdAt: string;
  readonly updatedAt: string;
  readonly revision: number;
}

/** O parceiro que o teste põe no serviço antes do `goto`. */
export interface PartnerSeed {
  readonly partnerId: string;
  readonly type: PartnerType;
  readonly name: string;
  readonly description?: string;
  readonly extensionElements?: JsonObject;
}

interface PartnerDraft {
  readonly partnerId: string;
  readonly fields: PartnerFields;
}

/** Um parceiro pelo nome, que só é único dentro do tipo. */
export interface PartnerName {
  readonly type: PartnerType;
  readonly name: string;
}

export interface PartnerUpdate {
  readonly current: StoredPartner;
  readonly fields: PartnerFields;
}

/** A ordem do `sort`, que recebe os dois lados soltos: por tipo e, dentro dele, por nome. */
function compareByTypeAndName(
  left: StoredPartner,
  right: StoredPartner,
): number {
  const byType = left.type.localeCompare(right.type);
  return byType === 0
    ? left.name.toLowerCase().localeCompare(right.name.toLowerCase())
    : byType;
}

function sameFields({ current, fields }: PartnerUpdate): boolean {
  return (
    current.name === fields.name &&
    current.description === fields.description &&
    JSON.stringify(current.extensionElements) ===
      JSON.stringify(fields.extensionElements)
  );
}

/**
 * Os parceiros do workspace no `process` simulado, novos em cada teste. Cada comando grava a versão nova do registro.
 */
export class PartnerStore {
  private readonly workspaceId: string;
  private readonly records = new Map<string, StoredPartner>();
  private created = 0;

  constructor(workspaceId: string) {
    this.workspaceId = workspaceId;
  }

  /** Põe o parceiro no serviço, no lugar do que tiver o mesmo id, na revisão 1. */
  seed({ partnerId, type, name, ...optional }: PartnerSeed): StoredPartner {
    const { description = null, extensionElements = {} } = optional;
    const fields = { type, name, description, extensionElements };
    return this.add({ partnerId, fields });
  }

  /** Os parceiros do workspace, por tipo e nome, ou só os de um tipo, como o serviço lista. */
  list(type?: PartnerType): readonly StoredPartner[] {
    return [...this.records.values()]
      .filter((partner) => type === undefined || partner.type === type)
      .sort(compareByTypeAndName);
  }

  /** O parceiro do workspace, ou a recusa `404 not_found`, como o serviço a faz. */
  get(partnerId: string): StoredPartner {
    const partner = this.records.get(partnerId);
    if (partner === undefined) {
      throw notFound(`O parceiro ${partnerId} não existe no workspace.`);
    }
    return partner;
  }

  /** O parceiro do tipo com o nome, ou `undefined`; use com `expect.poll` para esperar o comando do painel. */
  named({ type, name }: PartnerName): StoredPartner | undefined {
    return this.list(type).find((partner) => sameName(partner.name, name));
  }

  create(fields: PartnerFields): StoredPartner {
    return this.add({ partnerId: this.nextId(), fields });
  }

  /** Grava a alteração na revisão seguinte; sem mudança nenhuma, o parceiro fica como está, como no serviço. */
  update(update: PartnerUpdate): StoredPartner {
    const { current, fields } = update;
    if (sameFields(update)) {
      return current;
    }
    const changed = { ...current, ...fields, revision: current.revision + 1 };
    this.records.set(changed.partnerId, changed);
    return changed;
  }

  remove(partnerId: string): void {
    this.records.delete(partnerId);
  }

  private add({ partnerId, fields }: PartnerDraft): StoredPartner {
    const partner: StoredPartner = {
      partnerId,
      workspaceId: this.workspaceId,
      ...fields,
      createdAt: FIXED_TIME,
      updatedAt: FIXED_TIME,
      revision: 1,
    };
    this.records.set(partnerId, partner);
    return partner;
  }

  /** O próximo `partner-<n>` livre, sem colidir com o id de um parceiro semeado. */
  private nextId(): string {
    let id: string;
    do {
      this.created += 1;
      id = `partner-${this.created}`;
    } while (this.records.has(id));
    return id;
  }
}
