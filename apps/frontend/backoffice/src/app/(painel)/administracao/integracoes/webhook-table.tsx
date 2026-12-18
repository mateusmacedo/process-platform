import { CButton } from '@coreui/react';
import type { WebhookData } from '@/shared/api/webhook-contract';
import { WEBHOOK_EVENT_LABELS } from '@/shared/api/webhook-contract';

export interface WebhookTableProps {
  readonly webhooks: readonly WebhookData[];
  readonly onEdit: (webhook: WebhookData) => void;
  readonly onToggle: (webhook: WebhookData) => void;
  readonly onDeliveries: (webhook: WebhookData) => void;
  readonly onRemove: (webhook: WebhookData) => void;
}

function stateBadge(webhook: WebhookData): {
  readonly label: string;
  readonly className: string;
} {
  if (webhook.removalPending) {
    return { label: 'Em remoção', className: 'badge text-bg-warning' };
  }
  if (webhook.enabled) {
    return { label: 'Ligado', className: 'badge text-bg-success' };
  }
  return { label: 'Desligado', className: 'badge text-bg-secondary' };
}

function formatInstant(value: string): string {
  return new Date(value).toLocaleString('pt-BR');
}

/**
 * A lista das inscrições. Uma remoção que falhou no meio (`removalPending`) só deixa excluir e ver as entregas: editar
 * e ligar ou desligar voltariam `409 webhook_removal_pending`.
 */
export function WebhookTable({
  webhooks,
  onEdit,
  onToggle,
  onDeliveries,
  onRemove,
}: Readonly<WebhookTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table align-middle">
        <caption className="visually-hidden">
          Webhooks de saída do espaço
        </caption>
        <thead>
          <tr>
            <th scope="col">Nome</th>
            <th scope="col">URL</th>
            <th scope="col">Eventos</th>
            <th scope="col">Estado</th>
            <th scope="col">Criado em</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {webhooks.map((webhook) => {
            const badge = stateBadge(webhook);
            const locked = webhook.removalPending;
            return (
              <tr key={webhook.id}>
                <td>{webhook.name}</td>
                <td className="text-break">{webhook.url}</td>
                <td>
                  {webhook.events
                    .map((event) => WEBHOOK_EVENT_LABELS[event])
                    .join(', ')}
                </td>
                <td>
                  <span className={badge.className}>{badge.label}</span>
                </td>
                <td>{formatInstant(webhook.createdAt)}</td>
                <td className="text-nowrap">
                  <CButton
                    aria-label={`Editar ${webhook.name}`}
                    className="me-1"
                    color="secondary"
                    disabled={locked}
                    onClick={() => onEdit(webhook)}
                    size="sm"
                    type="button"
                    variant="outline"
                  >
                    Editar
                  </CButton>
                  <CButton
                    aria-label={`${webhook.enabled ? 'Desligar' : 'Ligar'} ${webhook.name}`}
                    className="me-1"
                    color="secondary"
                    disabled={locked}
                    onClick={() => onToggle(webhook)}
                    size="sm"
                    type="button"
                    variant="outline"
                  >
                    {webhook.enabled ? 'Desligar' : 'Ligar'}
                  </CButton>
                  <CButton
                    aria-label={`Entregas de ${webhook.name}`}
                    className="me-1"
                    color="secondary"
                    onClick={() => onDeliveries(webhook)}
                    size="sm"
                    type="button"
                    variant="outline"
                  >
                    Entregas
                  </CButton>
                  <CButton
                    aria-label={`Excluir ${webhook.name}`}
                    color="danger"
                    onClick={() => onRemove(webhook)}
                    size="sm"
                    type="button"
                    variant="outline"
                  >
                    Excluir
                  </CButton>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
