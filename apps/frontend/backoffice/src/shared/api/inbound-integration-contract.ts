/** Os tipos de integração de entrada, como o `integration` os chama no contrato. */
export const INBOUND_KINDS = [
  'CREATE_CARD',
  'SIGNAL_RUN',
  'PUBLISH_SIGNAL',
] as const;

export type InboundKind = (typeof INBOUND_KINDS)[number];

/** O resultado de uma recepção, como o `integration` o devolve em `outcome`. */
export const INBOUND_OUTCOMES = ['ACCEPTED', 'DUPLICATE', 'REJECTED'] as const;

export type InboundOutcome = (typeof INBOUND_OUTCOMES)[number];

/** O quadro e a coluna que uma integração de cartão cria os cartões. Só existe em `CREATE_CARD`. */
export interface InboundTarget {
  readonly boardId: string;
  readonly columnId: string;
}

/**
 * Uma integração de entrada, como o `integration` a devolve. `clientId`, `scope` e `eventsPath` ficam na lista; o
 * segredo não, e só sai na criação, em `InboundCreated`.
 */
export interface InboundIntegrationData {
  readonly id: string;
  readonly name: string;
  readonly kind: InboundKind;
  /** Só `CREATE_CARD` tem alvo; nos outros tipos o contrato não o manda. */
  readonly target: InboundTarget | null;
  readonly enabled: boolean;
  /** Uma revogação falhou no meio: a integração fica marcada e só pode ser revogada de novo. */
  readonly removalPending: boolean;
  readonly clientId: string;
  readonly scope: string;
  /** Caminho relativo do endereço de envio; a origem pública do serviço não passa pelo BFF. */
  readonly eventsPath: string;
  readonly revision: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

/**
 * A resposta da criação: a integração e, só nela, o segredo e o endereço do token. A repetição com a mesma chave de
 * idempotência não os devolve outra vez, por isso ambos podem vir `null`.
 */
export interface InboundCreated {
  readonly integration: InboundIntegrationData;
  readonly clientSecret: string | null;
  readonly tokenUrl: string | null;
}

/** Uma recepção de evento de fora: o resultado e o motivo, sem o corpo nem o segredo. */
export interface InboundReception {
  readonly receivedAt: string;
  /** Quem enviou, como o `integration` o identificou. Sempre preenchido no contrato. */
  readonly senderKey: string;
  readonly outcome: InboundOutcome;
  /** Por que o evento foi aceito ou recusado; `null` quando não há motivo a mostrar. */
  readonly reason: string | null;
  /** O tipo de integração que recebeu o evento (`CREATE_CARD`, `SIGNAL_RUN` ou `PUBLISH_SIGNAL`); `null` quando o serviço não o informa. */
  readonly kind: string | null;
  /** O resumo curto da recepção; `null` quando não há o que resumir. */
  readonly summary: string | null;
}
