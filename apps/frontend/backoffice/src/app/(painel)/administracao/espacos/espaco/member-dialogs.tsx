'use client';

import { useState } from 'react';

import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import {
  displayNameOf,
  type WorkspaceDetails,
  type WorkspaceMember,
} from '@/shared/api/access-contract';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import { RoleChecklist } from './role-checklist';

export type MemberDialog =
  | { readonly kind: 'roles'; readonly member: WorkspaceMember }
  | { readonly kind: 'remove'; readonly member: WorkspaceMember };

export interface MemberDialogsProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly dialog: MemberDialog | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

/** O diálogo aberto na lista de membros: trocar os papéis ou remover. */
export function MemberDialogs(props: Readonly<MemberDialogsProps>) {
  const { dialog } = props;
  if (dialog === null) {
    return null;
  }
  if (dialog.kind === 'roles') {
    return (
      <ChangeRolesDialog
        {...props}
        key={dialog.member.personId}
        member={dialog.member}
      />
    );
  }
  return <RemoveMemberDialog {...props} member={dialog.member} />;
}

interface MemberDialogProps extends MemberDialogsProps {
  readonly member: WorkspaceMember;
}

function ChangeRolesDialog({
  api,
  workspace,
  member,
  onClose,
  onChanged,
}: Readonly<MemberDialogProps>) {
  const toast = useToast();
  const [roles, setRoles] = useState<ReadonlySet<string>>(
    new Set(member.roles),
  );
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const name = displayNameOf(member);

  const save = async () => {
    setSaving(true);
    setFailure(null);
    const result = await api.assignMember({
      workspaceId: workspace.id,
      personId: member.personId,
      roles: [...roles],
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    toast.success(`Papéis de ${name} atualizados.`);
    onClose();
    onChanged();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmDisabled={roles.size === 0}
      confirmLabel="Salvar papéis"
      onCancel={onClose}
      onConfirm={save}
      title={`Papéis de ${name}`}
      visible
    >
      <RoleChecklist
        chosen={roles}
        legend="Marque os papéis do membro"
        onChange={setRoles}
        roles={workspace.roles}
      />
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}

function RemoveMemberDialog({
  api,
  workspace,
  member,
  onClose,
  onChanged,
}: Readonly<MemberDialogProps>) {
  const toast = useToast();
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const name = displayNameOf(member);

  const remove = async () => {
    setSaving(true);
    setFailure(null);
    const result = await api.removeMember({
      workspaceId: workspace.id,
      personId: member.personId,
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    toast.success(`${name} não participa mais de ${workspace.name}.`);
    onClose();
    onChanged();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmColor="danger"
      confirmLabel="Remover"
      onCancel={onClose}
      onConfirm={remove}
      title="Remover membro"
      visible
    >
      <p className="mb-0">
        {name} perde o acesso a {workspace.name}. Para voltar, alguém precisa
        incluir essa pessoa de novo.
      </p>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
