'use client';

import { CButton } from '@coreui/react';
import { useRouter } from 'next/navigation';
import { useState } from 'react';

import { useSession } from '@/core/session/session-context';
import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

const WORKSPACES_HREF = '/administracao/espacos';

export interface WorkspaceDeleteProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
  readonly name: string;
}

/** O botão que abre a confirmação de excluir o espaço; quem chama só o mostra a quem tem `workspace:manage`. */
export function WorkspaceDelete({
  api,
  workspaceId,
  name,
}: Readonly<WorkspaceDeleteProps>) {
  const [open, setOpen] = useState(false);

  return (
    <>
      <CButton
        color="danger"
        onClick={() => setOpen(true)}
        size="sm"
        type="button"
        variant="outline"
      >
        Excluir espaço
      </CButton>
      {open && (
        <DeleteDialog
          api={api}
          name={name}
          onClose={() => setOpen(false)}
          workspaceId={workspaceId}
        />
      )}
    </>
  );
}

interface DeleteDialogProps extends WorkspaceDeleteProps {
  readonly onClose: () => void;
}

function DeleteDialog({
  api,
  workspaceId,
  name,
  onClose,
}: Readonly<DeleteDialogProps>) {
  const toast = useToast();
  const session = useSession();
  const router = useRouter();
  const [deleting, setDeleting] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const removal = { workspaceId };
  const intent = useIntentKey(removal);

  const confirm = async () => {
    setDeleting(true);
    setFailure(null);
    const result = await api.deleteWorkspace({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setDeleting(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    intent.renew();
    toast.success(`Espaço "${name}" excluído.`);
    onClose();
    router.push(WORKSPACES_HREF);
    session.recheck?.();
  };

  return (
    <ConfirmModal
      busy={deleting}
      confirmColor="danger"
      confirmLabel={deleting ? 'Excluindo…' : 'Excluir espaço'}
      onCancel={onClose}
      onConfirm={confirm}
      title="Excluir o espaço"
      visible
    >
      <p>
        Você vai excluir o espaço <strong>{name}</strong>. Ele some das listas e
        ninguém mais o acessa.
      </p>
      <p className="mb-0">
        As execuções abertas do espaço serão canceladas, e o cancelamento não
        volta atrás. A exclusão não pode ser desfeita por esta tela.
      </p>
      {failure && (
        <div className="alert alert-danger mt-3 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
