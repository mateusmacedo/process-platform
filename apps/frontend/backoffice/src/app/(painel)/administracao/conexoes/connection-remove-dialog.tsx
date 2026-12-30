'use client';

import { useState } from 'react';

import type { ConnectionData } from '@/shared/api/connection-contract';
import { connectionErrorMessage } from '@/shared/api/connection-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

export interface ConnectionRemoveDialogProps {
  readonly connection: ConnectionData;
  readonly onClose: () => void;
  /** A conexão saiu: a lista precisa ser lida de novo. */
  readonly onRemoved: () => void;
}

/**
 * Remove a conexão. Quando uma versão publicada de um processo ainda a usa, o serviço recusa (`409 connection_in_use`)
 * e a janela fica aberta com o motivo.
 */
export function ConnectionRemoveDialog({
  connection,
  onClose,
  onRemoved,
}: Readonly<ConnectionRemoveDialogProps>) {
  const { connections: api } = usePanelApi();
  const toast = useToast();
  const [removing, setRemoving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const removal = {
    workspaceId: connection.workspaceId,
    connectionId: connection.connectionId,
    revision: connection.revision,
  };
  const intent = useIntentKey(removal);

  const remove = async () => {
    setRemoving(true);
    setFailure(null);
    const result = await api.removeConnection({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setRemoving(false);
    if (!result.ok) {
      setFailure(connectionErrorMessage(result.error));
      return;
    }
    intent.renew();
    toast.success(`Conexão "${connection.name}" removida.`);
    onRemoved();
    onClose();
  };

  return (
    <ConfirmModal
      busy={removing}
      confirmColor="danger"
      confirmLabel="Remover"
      onCancel={onClose}
      onConfirm={remove}
      title="Remover conexão"
      visible
    >
      <p className="mb-0">
        A conexão {connection.name} e o segredo guardado para ela serão
        apagados. Um processo que ainda a usa num rascunho só poderá ser
        publicado depois de escolher outra conexão.
      </p>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
