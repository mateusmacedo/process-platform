'use client';

import { useState } from 'react';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { WebhookData } from '@/shared/api/webhook-contract';
import { webhookErrorMessage } from '@/shared/api/webhook-errors';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

export interface WebhookRemoveDialogProps {
  readonly workspaceId: string;
  readonly webhook: WebhookData;
  readonly onClose: () => void;
  readonly onRemoved: () => void;
}

/** Confirma a exclusão de uma inscrição; a remoção que falha no meio fica marcada e pode ser tentada de novo. */
export function WebhookRemoveDialog({
  workspaceId,
  webhook,
  onClose,
  onRemoved,
}: Readonly<WebhookRemoveDialogProps>) {
  const { webhooks: api } = usePanelApi();
  const toast = useToast();
  const [intentKey] = useState(() => crypto.randomUUID());
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  const remove = async () => {
    setBusy(true);
    setFailure(null);
    const result = await api.removeWebhook({
      workspaceId,
      webhookId: webhook.id,
      revision: webhook.revision,
      idempotencyKey: intentKey,
    });
    setBusy(false);
    if (!result.ok) {
      setFailure(webhookErrorMessage(result.error));
      return;
    }
    toast.success(`Webhook "${webhook.name}" excluído.`);
    onRemoved();
    onClose();
  };

  return (
    <ConfirmModal
      busy={busy}
      confirmColor="danger"
      confirmLabel="Excluir webhook"
      onCancel={onClose}
      onConfirm={remove}
      title="Excluir webhook"
      visible
    >
      <p>
        O webhook <strong>{webhook.name}</strong> deixa de receber eventos e o
        segredo dele é apagado. Esta ação não pode ser desfeita.
      </p>
      {failure && (
        <div className="alert alert-danger mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
