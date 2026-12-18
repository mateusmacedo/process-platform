'use client';

import { useState } from 'react';

import type { AutomationData } from '@/shared/api/automation-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

const REVISION_MISSING =
  'O quadro não informou a versão da automação. Feche a janela e tente de novo.';

export interface AutomationRemoveDialogProps {
  readonly workspaceId: string;
  readonly boardId: string;
  readonly automation: AutomationData;
  readonly onClose: () => void;
  readonly onRemoved: () => void;
}

/**
 * A confirmação de excluir. A exclusão leva a revisão lida agora: se a automação mudou em outro lugar, o `board` recusa
 * com `412` e a tela pede para abrir de novo, em vez de apagar uma versão que a pessoa não viu.
 */
export function AutomationRemoveDialog(
  props: Readonly<AutomationRemoveDialogProps>,
) {
  const { workspaceId, boardId, automation, onClose, onRemoved } = props;
  const { automations: api } = usePanelApi();
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  const remove = async () => {
    setBusy(true);
    setFailure(null);
    const current = await api.getAutomation({
      workspaceId,
      boardId,
      automationId: automation.id,
    });
    if (!current.ok) {
      setBusy(false);
      setFailure(boardErrorMessage(current.error));
      return;
    }
    if (current.value.revision === null) {
      setBusy(false);
      setFailure(REVISION_MISSING);
      return;
    }
    const removal = await api.removeAutomation({
      workspaceId,
      boardId,
      automationId: automation.id,
      revision: current.value.revision,
      idempotencyKey: crypto.randomUUID(),
    });
    setBusy(false);
    if (!removal.ok) {
      setFailure(boardErrorMessage(removal.error));
      return;
    }
    toast.success(`Automação "${automation.name}" excluída.`);
    onRemoved();
    onClose();
  };

  return (
    <ConfirmModal
      busy={busy}
      confirmColor="danger"
      confirmLabel="Excluir automação"
      onCancel={onClose}
      onConfirm={remove}
      title="Excluir automação"
      visible
    >
      <p className="mb-0">
        A automação "{automation.name}" deixa de rodar neste quadro. Os cartões
        que ela já mudou continuam como estão.
      </p>
      {failure !== null && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
