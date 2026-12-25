export type InboundKindName =
  | 'CREATE_CARD'
  | 'SIGNAL_RUN'
  | 'PUBLISH_SIGNAL'
  | 'PUBLISH_MESSAGE';

export type InboundOutcomeName = 'ACCEPTED' | 'DUPLICATE' | 'REJECTED';

export interface StoredInbound {
  readonly id: string;
  name: string;
  readonly kind: InboundKindName;
  /** `null` fora de `CREATE_CARD`, onde o serviço não manda alvo nem o devolve. */
  readonly target: {
    readonly boardId: string;
    readonly columnId: string;
  } | null;
  enabled: boolean;
  removalPending: boolean;
  revision: number;
  readonly createdAt: string;
  updatedAt: string;
  readonly secret: string;
}

export interface StoredReception {
  readonly receivedAt: string;
  /** Quem enviou; o contrato não deixa nulo. */
  readonly senderKey: string;
  readonly outcome: InboundOutcomeName;
  /** `null` quando o serviço não tem motivo a mostrar. */
  readonly reason: string | null;
  /** O tipo de integração que recebeu o evento, ou `null` quando o serviço não o informa. */
  readonly kind: InboundKindName | null;
  /** O resumo curto da recepção, ou `null`. */
  readonly summary: string | null;
}

/** As operações que aceitam uma recusa preparada pelo teste, como o `failNext` dos outros fakes. */
export type InboundOperation = 'create' | 'change' | 'revoke' | 'receptions';

export interface InboundRefusal {
  readonly status: number;
  readonly code: string;
  readonly message: string;
}

export const INBOUND_WORLD_TIME = '2026-12-18T12:00:00.000Z';

/** O limite de integrações de entrada por workspace, como o `integration` o aplica. */
export const INBOUND_LIMIT = 20;

/** Os campos de uma integração semeada pelo teste; o segredo e as datas o mundo põe. */
export type SeedInbound = Omit<
  StoredInbound,
  'secret' | 'createdAt' | 'updatedAt' | 'removalPending' | 'revision'
> & {
  readonly removalPending?: boolean;
  readonly revision?: number;
};

/** As integrações de entrada do `integration` simulado, em memória: o segredo sai só na criação e as recepções são as que o teste põe. */
export class InboundWorld {
  private readonly integrations = new Map<string, StoredInbound>();
  private readonly receptions = new Map<string, StoredReception[]>();
  private readonly refusals = new Map<InboundOperation, InboundRefusal>();
  private sequence = 0;

  seed(integration: SeedInbound): void {
    this.integrations.set(integration.id, {
      ...integration,
      removalPending: integration.removalPending ?? false,
      revision: integration.revision ?? 1,
      createdAt: INBOUND_WORLD_TIME,
      updatedAt: INBOUND_WORLD_TIME,
      secret: `inbound_seed_${integration.id}`,
    });
  }

  /** As recepções de uma integração, da mais recente para a mais antiga, como o serviço as devolve. */
  seedReceptions(
    integrationId: string,
    items: readonly StoredReception[],
  ): void {
    this.receptions.set(integrationId, [...items]);
  }

  /** A próxima recusa da operação; quem a pede é o próximo pedido dela, e os seguintes voltam ao normal. */
  refuseNext(operation: InboundOperation, refusal: InboundRefusal): void {
    this.refusals.set(operation, refusal);
  }

  takeRefusal(operation: InboundOperation): InboundRefusal | undefined {
    const refusal = this.refusals.get(operation);
    this.refusals.delete(operation);
    return refusal;
  }

  nextId(): string {
    this.sequence += 1;
    return `in-e2e-${this.sequence}`;
  }

  /** O segredo de uma integração criada no teste: o teste confere que ele só sai na criação. */
  secretOf(integrationId: string): string | undefined {
    return this.integrations.get(integrationId)?.secret;
  }

  find(integrationId: string): StoredInbound | undefined {
    return this.integrations.get(integrationId);
  }

  add(integration: StoredInbound): void {
    this.integrations.set(integration.id, integration);
  }

  remove(integrationId: string): void {
    this.integrations.delete(integrationId);
  }

  all(): StoredInbound[] {
    return [...this.integrations.values()];
  }

  receptionsOf(integrationId: string): StoredReception[] {
    return this.receptions.get(integrationId) ?? [];
  }
}
