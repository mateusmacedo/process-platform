'use client';

import { CButton } from '@coreui/react';
import { useCallback, useRef, useState } from 'react';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type {
  WebhookData,
  WebhookDelivery,
} from '@/shared/api/webhook-contract';
import {
  WEBHOOK_EVENT_LABELS,
  WEBHOOK_EVENTS,
  type WebhookEventType,
} from '@/shared/api/webhook-contract';
import { webhookErrorMessage } from '@/shared/api/webhook-errors';
import { usePagedList } from '@/shared/hooks/use-paged-list';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import {
  deliveryResultText,
  deliveryStateLabel,
  isRedeliverable,
} from './webhook-delivery-view';

export interface WebhookDeliveriesDialogProps {
  readonly workspaceId: string;
  readonly webhook: WebhookData;
  readonly onClose: () => void;
}

function eventLabel(eventType: string): string {
  const known = WEBHOOK_EVENTS.find(
    (event: WebhookEventType) => event === eventType,
  );
  return known === undefined ? eventType : WEBHOOK_EVENT_LABELS[known];
}

function formatInstant(value: string | null): string {
  return value === null ? '—' : new Date(value).toLocaleString('pt-BR');
}

interface DeliveryRowProps {
  readonly delivery: WebhookDelivery;
  readonly busy: boolean;
  readonly onRedeliver: (delivery: WebhookDelivery) => void;
}

function DeliveryRow({
  delivery,
  busy,
  onRedeliver,
}: Readonly<DeliveryRowProps>) {
  return (
    <tr>
      <td>{eventLabel(delivery.eventType)}</td>
      <td>{deliveryStateLabel(delivery.state)}</td>
      <td>{delivery.attempts}</td>
      <td>{delivery.lastStatusCode ?? '—'}</td>
      <td>{formatInstant(delivery.nextAttemptAt)}</td>
      <td>{deliveryResultText(delivery)}</td>
      <td>
        {isRedeliverable(delivery) && (
          <CButton
            aria-label={`Reenviar entrega de ${eventLabel(delivery.eventType)}`}
            color="secondary"
            disabled={busy}
            onClick={() => onRedeliver(delivery)}
            size="sm"
            type="button"
            variant="outline"
          >
            Reenviar
          </CButton>
        )}
      </td>
    </tr>
  );
}

/**
 * As entregas de uma inscrição, da mais nova para a mais antiga, com o reenvio das entregues e das que falharam. O
 * reenvio leva uma chave por entrega, repetida se a tentativa falhar e a pessoa tentar de novo.
 */
export function WebhookDeliveriesDialog({
  workspaceId,
  webhook,
  onClose,
}: Readonly<WebhookDeliveriesDialogProps>) {
  const { webhooks: api } = usePanelApi();
  const toast = useToast();
  const readPage = useCallback(
    (cursor?: string) =>
      api.listDeliveries({ workspaceId, webhookId: webhook.id, cursor }),
    [api, workspaceId, webhook.id],
  );
  const list = usePagedList({ readPage, messageOf: webhookErrorMessage });
  const keys = useRef(new Map<string, string>());
  const [busyId, setBusyId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const redeliver = async (delivery: WebhookDelivery) => {
    const existing = keys.current.get(delivery.id);
    const idempotencyKey = existing ?? crypto.randomUUID();
    keys.current.set(delivery.id, idempotencyKey);
    setBusyId(delivery.id);
    setNotice(null);
    const result = await api.redeliver({
      workspaceId,
      webhookId: webhook.id,
      deliveryId: delivery.id,
      idempotencyKey,
    });
    setBusyId(null);
    if (!result.ok) {
      setNotice(webhookErrorMessage(result.error));
      return;
    }
    keys.current.delete(delivery.id);
    toast.success('Reenvio agendado para já.');
    list.reload();
  };

  return (
    <ConfirmModal
      cancelLabel="Fechar"
      confirmLabel="Atualizar"
      onCancel={onClose}
      onConfirm={list.reload}
      title={`Entregas de "${webhook.name}"`}
      visible
    >
      {list.phase.kind === 'loading' && (
        <LoadingState label="Carregando as entregas…" />
      )}
      {list.phase.kind === 'failed' && (
        <ErrorState message={list.phase.message} onRetry={list.retry} />
      )}
      {list.phase.kind === 'ready' && list.items.length === 0 && (
        <EmptyState message="Nenhuma entrega ainda. Elas aparecem quando um evento assinado acontece." />
      )}
      {list.phase.kind === 'ready' && list.items.length > 0 && (
        <div className="table-responsive">
          <table className="table table-sm align-middle">
            <caption className="visually-hidden">Entregas da inscrição</caption>
            <thead>
              <tr>
                <th scope="col">Evento</th>
                <th scope="col">Estado</th>
                <th scope="col">Tentativas</th>
                <th scope="col">Último código HTTP</th>
                <th scope="col">Próxima tentativa</th>
                <th scope="col">Resultado</th>
                <th scope="col">
                  <span className="visually-hidden">Ações</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {list.items.map((delivery) => (
                <DeliveryRow
                  busy={busyId !== null}
                  delivery={delivery}
                  key={delivery.id}
                  onRedeliver={(target) => void redeliver(target)}
                />
              ))}
            </tbody>
          </table>
        </div>
      )}
      {list.hasMore && (
        <CButton
          color="secondary"
          disabled={list.loadingMore}
          onClick={list.loadMore}
          type="button"
          variant="ghost"
        >
          Carregar mais
        </CButton>
      )}
      <div aria-live="polite" className="mt-2">
        {notice && (
          <div className="alert alert-danger mb-0" role="alert">
            {notice}
          </div>
        )}
      </div>
    </ConfirmModal>
  );
}
