'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type { WorkspaceRole } from '@/shared/api/access-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import { roleText } from './current-values';
import { RecordRefusal } from './record-refusal';
import { isStaleRevision } from './stale-reading';

export interface RoleDeleteProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
  readonly role: WorkspaceRole;
  /** Relê o espaço: depois de excluir, ou quando a recusa diz que o papel mudou. */
  readonly onDeleted: () => void;
}

/** O botão que abre a confirmação de excluir o papel; quem chama só o mostra a quem tem `roles:manage`. */
export function RoleDelete({
  api,
  workspaceId,
  role,
  onDeleted,
}: Readonly<RoleDeleteProps>) {
  const [open, setOpen] = useState(false);

  return (
    <>
      <CButton
        aria-label={`Excluir o papel ${role.name}`}
        color="danger"
        onClick={() => setOpen(true)}
        size="sm"
        type="button"
        variant="outline"
      >
        Excluir
      </CButton>
      {open && (
        <RoleDeleteDialog
          api={api}
          onClose={() => setOpen(false)}
          onDeleted={onDeleted}
          role={role}
          workspaceId={workspaceId}
        />
      )}
    </>
  );
}

interface RoleDeleteDialogProps extends RoleDeleteProps {
  readonly onClose: () => void;
}

function RoleDeleteDialog({
  api,
  workspaceId,
  role,
  onClose,
  onDeleted,
}: Readonly<RoleDeleteDialogProps>) {
  const toast = useToast();
  const [deleting, setDeleting] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const removal = { workspaceId, roleId: role.id, revision: role.revision };
  const intent = useIntentKey(removal);

  const confirm = async () => {
    setDeleting(true);
    setRefusal(null);
    const result = await api.deleteRole({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setDeleting(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (isStaleRevision(result.error)) {
        onDeleted();
      }
      return;
    }
    intent.renew();
    toast.success(`Papel "${role.name}" excluído.`);
    onClose();
    onDeleted();
  };

  return (
    <ConfirmModal
      busy={deleting}
      confirmColor="danger"
      confirmLabel={deleting ? 'Excluindo…' : 'Excluir papel'}
      onCancel={onClose}
      onConfirm={confirm}
      title="Excluir o papel"
      visible
    >
      <p>
        Você vai excluir o papel <strong>{role.name}</strong>. Só é possível
        excluir um papel que nenhum membro tem.
      </p>
      <p className="mb-0">A exclusão não pode ser desfeita por esta tela.</p>
      <RecordRefusal current={roleText(role)} error={refusal} />
    </ConfirmModal>
  );
}
