import type {
  DeliveryState,
  WebhookDelivery,
} from '@/shared/api/webhook-contract';

const STATE_LABELS: Readonly<Record<DeliveryState, string>> = {
  pending: 'Pendente',
  in_progress: 'Em andamento',
  delivered: 'Entregue',
  failed: 'Falhou',
};

/** As razões de recusa que o `integration` grava no resumo da última resposta, com o texto da tela. */
const REFUSAL_TEXTS: ReadonlyMap<string, string> = new Map([
  ['destino_recusado', 'Destino recusado: o endereço não é permitido.'],
  ['inscricao_desligada', 'Cancelada: a inscrição estava desligada.'],
  ['inscricao_removida', 'Cancelada: a inscrição foi removida.'],
]);

export function deliveryStateLabel(state: DeliveryState): string {
  return STATE_LABELS[state];
}

/**
 * O que a entrega diz sobre o resultado: a razão de recusa em PT-BR quando o resumo é uma delas, e o resumo cru (que
 * o React escapa) nos demais casos.
 */
export function deliveryResultText(delivery: WebhookDelivery): string {
  const summary = delivery.lastResponseSummary;
  if (summary === null) {
    return '—';
  }
  return REFUSAL_TEXTS.get(summary) ?? summary;
}

/** Só a entrega já terminada (entregue ou que falhou) pode ser reenviada. */
export function isRedeliverable(delivery: WebhookDelivery): boolean {
  return delivery.state === 'delivered' || delivery.state === 'failed';
}
