'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { AccessApi } from '@/shared/api/access-api';
import {
  displayNameOf,
  type Person,
  type WorkspaceDetails,
  type WorkspaceMember,
} from '@/shared/api/access-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { PersonPicker } from '@/shared/ui/person-picker';
import { EmptyState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import { roleNames } from './current-values';
import { InvitePerson } from './invite-person';
import { MemberActions } from './member-actions';
import { type MemberDialog, MemberDialogs } from './member-dialogs';
import { RecordRefusal } from './record-refusal';
import { RoleChecklist } from './role-checklist';
import { changedSinceReading } from './stale-reading';

const READ_ONLY_TEXT =
  'Você pode ver os membros deste espaço, mas não alterá-los.';
const ONLY_ATTRIBUTES_TEXT =
  'Você pode mudar os atributos dos membros deste espaço, mas não incluir, remover nem trocar papéis.';

export interface MembersPanelProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly canManage: boolean;
  readonly canManageAttributes: boolean;
  readonly onChanged: () => void;
}

/**
 * Quem participa do espaço, com quais papéis e atributos; com `members:manage`, inclui, troca papéis e remove, e com
 * `workspace:manage`, muda os atributos.
 */
export function MembersPanel({
  api,
  workspace,
  canManage,
  canManageAttributes,
  onChanged,
}: Readonly<MembersPanelProps>) {
  const [dialog, setDialog] = useState<MemberDialog | null>(null);

  return (
    <>
      {canManage ? (
        <>
          <InvitePerson api={api} onInvited={onChanged} workspace={workspace} />
          <AddMember api={api} onAdded={onChanged} workspace={workspace} />
        </>
      ) : (
        <p className="text-body-secondary">
          {canManageAttributes ? ONLY_ATTRIBUTES_TEXT : READ_ONLY_TEXT}
        </p>
      )}
      <MemberList
        canManage={canManage}
        canManageAttributes={canManageAttributes}
        onOpen={setDialog}
        workspace={workspace}
      />
      <MemberDialogs
        api={api}
        dialog={dialog}
        onChanged={onChanged}
        onClose={() => setDialog(null)}
        workspace={workspace}
      />
    </>
  );
}

interface MemberListProps {
  readonly workspace: WorkspaceDetails;
  readonly canManage: boolean;
  readonly canManageAttributes: boolean;
  readonly onOpen: (dialog: MemberDialog) => void;
}

function MemberList({
  workspace,
  canManage,
  canManageAttributes,
  onOpen,
}: Readonly<MemberListProps>) {
  if (workspace.members.length === 0) {
    return <EmptyState message="Ninguém participa deste espaço ainda." />;
  }
  const hasActions = canManage || canManageAttributes;
  return (
    <table className="table align-middle">
      <caption className="visually-hidden">Membros de {workspace.name}</caption>
      <thead>
        <tr>
          <th scope="col">Pessoa</th>
          <th scope="col">Papéis</th>
          {hasActions && <th scope="col">Ações</th>}
        </tr>
      </thead>
      <tbody>
        {workspace.members.map((member) => (
          <tr key={member.personId}>
            <td>
              <span className="d-block">
                {displayNameOf(member)}
                {member.status === 'pending' && (
                  <span className="badge text-bg-warning ms-2">
                    Convite pendente
                  </span>
                )}
              </span>
              {member.name && member.email && (
                <span className="small text-body-secondary">
                  {member.email}
                </span>
              )}
            </td>
            <td>
              {roleNames({ workspace, member })}
              <AttributeList member={member} />
            </td>
            {hasActions && (
              <td>
                <MemberActions
                  canManage={canManage}
                  canManageAttributes={canManageAttributes}
                  member={member}
                  onOpen={onOpen}
                />
              </td>
            )}
          </tr>
        ))}
      </tbody>
    </table>
  );
}

interface AttributeListProps {
  readonly member: WorkspaceMember;
}

function AttributeList({ member }: Readonly<AttributeListProps>) {
  const attributes = Object.entries(member.attributes);
  if (attributes.length === 0) {
    return null;
  }
  return (
    <ul
      aria-label={`Atributos de ${displayNameOf(member)}`}
      className="list-unstyled small text-body-secondary mb-0"
    >
      {attributes.map(([key, value]) => (
        <li key={key}>
          {key}: {value}
        </li>
      ))}
    </ul>
  );
}

interface AddMemberProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly onAdded: () => void;
}

function AddMember({ api, workspace, onAdded }: Readonly<AddMemberProps>) {
  const toast = useToast();
  const [person, setPerson] = useState<Person | null>(null);
  const [roles, setRoles] = useState<ReadonlySet<string>>(new Set());
  useFormGuard({
    value: { person, roles: [...roles] },
    pristine: { person: null, roles: [] },
  });
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const existing = workspace.members.find(
    (member) => member.personId === person?.id,
  );
  const assignment = {
    workspaceId: workspace.id,
    personId: person?.id ?? '',
    roles: [...roles],
    revision: existing?.revision ?? 0,
  };
  const intent = useIntentKey(assignment);

  const add = async () => {
    if (person === null || roles.size === 0 || saving) {
      return;
    }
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
        onAdded();
      }
      return;
    }
    intent.renew();
    toast.success(
      `${displayNameOf(person)} agora participa de ${workspace.name}.`,
    );
    setPerson(null);
    setRoles(new Set());
    onAdded();
  };

  return (
    <section aria-label="Adicionar membro" className="border rounded p-3 mb-4">
      <h2 className="h6">Adicionar membro</h2>
      <PersonPicker api={api} onSelect={setPerson} selected={person} />
      {person && (
        <div className="mt-3">
          {existing && (
            <p className="small text-body-secondary">
              {displayNameOf(person)} já participa; os papéis marcados
              substituem os atuais.
            </p>
          )}
          <RoleChecklist
            chosen={roles}
            legend={`Papéis de ${displayNameOf(person)}`}
            onChange={setRoles}
            roles={workspace.roles}
          />
          <CButton
            className="mt-2"
            color="primary"
            disabled={saving || roles.size === 0}
            onClick={add}
            type="button"
          >
            Adicionar ao espaço
          </CButton>
        </div>
      )}
      <RecordRefusal
        current={
          existing
            ? `papéis ${roleNames({ workspace, member: existing })}`
            : 'a pessoa não participa do espaço.'
        }
        error={refusal}
      />
    </section>
  );
}
