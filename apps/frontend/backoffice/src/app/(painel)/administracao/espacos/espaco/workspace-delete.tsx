'use client';

import { CButton } from '@coreui/react';
import { useRouter } from 'next/navigation';
import { useState } from 'react';

import { useSession } from '@/core/session/session-context';
import type { AccessApi } from '@/shared/api/access-api';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import { RecordRefusal } from './record-refusal';
import { changedSinceReading } from './stale-reading';

const WORKSPACES_HREF = '/administracao/espacos';

export interface WorkspaceDeleteProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
  readonly name: string;
  readonly revision: number;
  readonly onChanged: () => void;
}

/** O botão que abre a confirmação de excluir o espaço; quem chama só o mostra a quem tem `workspace:manage`. */
export function WorkspaceDelete({
  api,
  workspaceId,
  name,
  revision,
  onChanged,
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
          onChanged={onChanged}
          revision={revision}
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
  revision,
  onChanged,
  onClose,
}: Readonly<DeleteDialogProps>) {
  const toast = useToast();
  const session = useSession();
  const router = useRouter();
  const [deleting, setDeleting] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const removal = { workspaceId, revision };
  const intent = useIntentKey(removal);

  const confirm = async () => {
    setDeleting(true);
    setRefusal(null);
    const result = await api.deleteWorkspace({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setDeleting(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (changedSinceReading(result.error)) {
        onChanged();
      }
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
      <RecordRefusal current={name} error={refusal} />
    </ConfirmModal>
  );
}
