/** Os eventos que um webhook pode assinar, como o `integration` os chama no contrato. */
export const WEBHOOK_EVENTS = [
  'card.created',
  'card.moved',
  'task.decided',
  'run.closed',
] as const;

export type WebhookEventType = (typeof WEBHOOK_EVENTS)[number];

/** O rótulo de cada evento na tela; o nome técnico só aparece no envelope enviado ao destino. */
export const WEBHOOK_EVENT_LABELS: Readonly<Record<WebhookEventType, string>> =
  {
    'card.created': 'Card criado',
    'card.moved': 'Card movido',
    'task.decided': 'Tarefa decidida',
    'run.closed': 'Execução encerrada',
  };

/** Estados de uma entrega, como o `integration` os devolve em `state`. */
export const DELIVERY_STATES = [
  'pending',
  'in_progress',
  'delivered',
  'failed',
] as const;

export type DeliveryState = (typeof DELIVERY_STATES)[number];

/**
 * Uma inscrição de webhook de saída, como o `integration` a devolve. O segredo não vem aqui: só na criação, em
 * `WebhookCreated`.
 */
export interface WebhookData {
  readonly id: string;
  readonly name: string;
  readonly url: string;
  readonly events: readonly WebhookEventType[];
  readonly enabled: boolean;
  /** Uma remoção falhou no meio: a inscrição fica marcada e só pode ser excluída de novo. */
  readonly removalPending: boolean;
  readonly revision: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

/** A resposta da criação: a inscrição e, só nessa resposta, o segredo `whsec_...`. */
export interface WebhookCreated {
  readonly webhook: WebhookData;
  /** Ausente quando a repetição com a mesma chave de idempotência não devolve o segredo outra vez. */
  readonly secret: string | null;
}

/** Uma tentativa de entrega de um evento a um webhook. */
export interface WebhookDelivery {
  readonly id: string;
  readonly eventId: string;
  readonly eventType: string;
  readonly state: DeliveryState;
  readonly attempts: number;
  readonly lastStatusCode: number | null;
  /** Razão ou resumo da última resposta; as razões de recusa vêm com o código fixo do `integration`. */
  readonly lastResponseSummary: string | null;
  readonly nextAttemptAt: string | null;
  readonly createdAt: string;
}
