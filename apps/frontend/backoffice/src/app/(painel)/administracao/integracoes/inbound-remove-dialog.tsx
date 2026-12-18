'use client';

import { useState } from 'react';
import type { InboundIntegrationData } from '@/shared/api/inbound-integration-contract';
import { inboundErrorMessage } from '@/shared/api/inbound-integration-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

export interface InboundRemoveDialogProps {
  readonly workspaceId: string;
  readonly integration: InboundIntegrationData;
  readonly onClose: () => void;
  readonly onRevoked: () => void;
}

/**
 * Confirma a revogação de uma integração de entrada. A credencial deixa de valer, e os eventos já aceitos continuam
 * aceitos; uma revogação que falha no meio fica marcada e pode ser repetida.
 */
export function InboundRemoveDialog({
  workspaceId,
  integration,
  onClose,
  onRevoked,
}: Readonly<InboundRemoveDialogProps>) {
  const { inboundIntegrations: api } = usePanelApi();
  const toast = useToast();
  const [intentKey] = useState(() => crypto.randomUUID());
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  const revoke = async () => {
    setBusy(true);
    setFailure(null);
    const result = await api.revokeIntegration({
      workspaceId,
      integrationId: integration.id,
      revision: integration.revision,
      idempotencyKey: intentKey,
    });
    setBusy(false);
    if (!result.ok) {
      setFailure(inboundErrorMessage(result.error));
      return;
    }
    toast.success(`Integração "${integration.name}" revogada.`);
    onRevoked();
    onClose();
  };

  return (
    <ConfirmModal
      busy={busy}
      confirmColor="danger"
      confirmLabel="Revogar integração"
      onCancel={onClose}
      onConfirm={revoke}
      title="Revogar integração"
      visible
    >
      <p>
        A credencial de <strong>{integration.name}</strong> deixa de valer. Os
        eventos já aceitos continuam aceitos.
      </p>
      {failure && (
        <div className="alert alert-danger mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
