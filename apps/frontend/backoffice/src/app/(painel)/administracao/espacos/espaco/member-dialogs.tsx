'use client';

import { useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { AccessApi } from '@/shared/api/access-api';
import {
  displayNameOf,
  type WorkspaceDetails,
  type WorkspaceMember,
} from '@/shared/api/access-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';
import { LEFT_WORKSPACE_TEXT, roleNames } from './current-values';
import { MemberAttributesDialog } from './member-attributes-dialog';
import { RecordRefusal } from './record-refusal';
import { RoleChecklist } from './role-checklist';
import { changedSinceReading } from './stale-reading';

export type MemberDialog =
  | { readonly kind: 'roles'; readonly member: WorkspaceMember }
  | { readonly kind: 'attributes'; readonly member: WorkspaceMember }
  | { readonly kind: 'remove'; readonly member: WorkspaceMember };

export interface MemberDialogsProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly dialog: MemberDialog | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

/** O diálogo aberto na lista de membros: trocar os papéis, mudar os atributos ou remover. */
export function MemberDialogs(props: Readonly<MemberDialogsProps>) {
  const { dialog, workspace } = props;
  if (dialog === null) {
    return null;
  }
  const found = workspace.members.find(
    (candidate) => candidate.personId === dialog.member.personId,
  );
  const reading = {
    member: found ?? dialog.member,
    left: found === undefined,
  };
  if (dialog.kind === 'roles') {
    return (
      <ChangeRolesDialog
        {...props}
        {...reading}
        key={reading.member.personId}
      />
    );
  }
  if (dialog.kind === 'attributes') {
    return <MemberAttributesDialog {...props} {...reading} />;
  }
  return <RemoveMemberDialog {...props} {...reading} />;
}

interface MemberDialogProps extends MemberDialogsProps {
  readonly member: WorkspaceMember;
  /** A pessoa já não está na lista relida. */
  readonly left: boolean;
}

function sortedByName(names: Iterable<string>): string[] {
  return [...names].sort((first, second) => first.localeCompare(second));
}

function ChangeRolesDialog({
  api,
  workspace,
  member,
  left,
  onClose,
  onChanged,
}: Readonly<MemberDialogProps>) {
  const toast = useToast();
  const [roles, setRoles] = useState<ReadonlySet<string>>(
    new Set(member.roles),
  );
  useFormGuard({
    value: sortedByName(roles),
    pristine: sortedByName(member.roles),
  });
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const name = displayNameOf(member);
  const assignment = {
    workspaceId: workspace.id,
    personId: member.personId,
    roles: [...roles],
    revision: left ? 0 : member.revision,
  };
  const intent = useIntentKey(assignment);

  const save = async () => {
    setSaving(true);
    setRefusal(null);
    const result = await api.assignMember({
      ...assignment,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (changedSinceReading(result.error)) {
        onChanged();
      }
      return;
    }
    intent.renew();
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
      <RecordRefusal
        current={
          left
            ? LEFT_WORKSPACE_TEXT
            : `papéis ${roleNames({ workspace, member })}`
        }
        error={refusal}
      />
    </ConfirmModal>
  );
}

function RemoveMemberDialog({
  api,
  workspace,
  member,
  left,
  onClose,
  onChanged,
}: Readonly<MemberDialogProps>) {
  const toast = useToast();
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const name = displayNameOf(member);
  const removal = {
    workspaceId: workspace.id,
    personId: member.personId,
    revision: member.revision,
  };
  const intent = useIntentKey(removal);

  const remove = async () => {
    setSaving(true);
    setRefusal(null);
    const result = await api.removeMember({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (changedSinceReading(result.error)) {
        onChanged();
      }
      return;
    }
    intent.renew();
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
        {member.groups.length > 0 &&
          ' A pessoa também sai dos grupos, cargos e unidades em que está.'}
      </p>
      <RecordRefusal
        current={
          left
            ? LEFT_WORKSPACE_TEXT
            : `papéis ${roleNames({ workspace, member })}`
        }
        error={refusal}
      />
    </ConfirmModal>
  );
}
