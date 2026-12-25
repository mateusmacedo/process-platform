import { InboundWorld } from './inbound-world';

/** Os nomes que o `integration` aceita e devolve, com a versão do esquema, como o `WebhookEventName` do contrato. */
export type WebhookEventName =
  | 'card.created.v1'
  | 'card.moved.v1'
  | 'task.decided.v1'
  | 'run.closed.v1'
  | 'message.sent.v1';

export interface StoredWebhook {
  readonly id: string;
  name: string;
  url: string;
  events: WebhookEventName[];
  enabled: boolean;
  removalPending: boolean;
  revision: number;
  readonly createdAt: string;
  updatedAt: string;
  readonly secret: string;
}

export interface StoredDelivery {
  readonly id: string;
  readonly webhookId: string;
  readonly eventType: WebhookEventName;
  readonly state: 'pending' | 'in_progress' | 'delivered' | 'failed';
  readonly attempts: number;
  readonly lastStatusCode: number | null;
  readonly lastResponseSummary: string | null;
  readonly createdAt: string;
}

export const WEBHOOK_WORLD_TIME = '2026-12-16T12:00:00.000Z';

/**
 * O estado do `integration` simulado no navegador, em memória e de uso único por teste: as inscrições de webhook e as
 * integrações de entrada (`inbound`), que o mesmo serviço serve.
 */
export class WebhookWorld {
  readonly workspaceId: string;
  readonly inbound = new InboundWorld();
  private readonly webhooks = new Map<string, StoredWebhook>();
  private readonly deliveries: StoredDelivery[] = [];
  private sequence = 0;

  constructor(params: { readonly workspaceId: string }) {
    this.workspaceId = params.workspaceId;
  }

  seed(
    webhook: Omit<
      StoredWebhook,
      'secret' | 'createdAt' | 'updatedAt' | 'removalPending'
    > & { removalPending?: boolean },
  ): void {
    this.webhooks.set(webhook.id, {
      ...webhook,
      removalPending: webhook.removalPending ?? false,
      createdAt: WEBHOOK_WORLD_TIME,
      updatedAt: WEBHOOK_WORLD_TIME,
      secret: `whsec_seed_${webhook.id}`,
    });
  }

  seedDelivery(delivery: StoredDelivery): void {
    this.deliveries.push(delivery);
  }

  /** O próximo id de inscrição, na ordem em que as criações chegam. */
  nextWebhookId(): string {
    this.sequence += 1;
    return `wh-e2e-${this.sequence}`;
  }

  /** O segredo de uma inscrição criada no teste: o teste confere que ele só sai na criação. */
  secretOf(webhookId: string): string | undefined {
    return this.webhooks.get(webhookId)?.secret;
  }

  find(webhookId: string): StoredWebhook | undefined {
    return this.webhooks.get(webhookId);
  }

  remove(webhookId: string): void {
    this.webhooks.delete(webhookId);
  }

  add(webhook: StoredWebhook): void {
    this.webhooks.set(webhook.id, webhook);
  }

  all(): StoredWebhook[] {
    return [...this.webhooks.values()];
  }

  deliveriesOf(webhookId: string): StoredDelivery[] {
    return this.deliveries.filter(
      (delivery) => delivery.webhookId === webhookId,
    );
  }

  findDelivery(deliveryId: string): StoredDelivery | undefined {
    return this.deliveries.find((delivery) => delivery.id === deliveryId);
  }
}
