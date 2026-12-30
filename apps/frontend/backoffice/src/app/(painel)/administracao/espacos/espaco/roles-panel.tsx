'use client';

import { CButton } from '@coreui/react';
import { useCallback, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import type {
  WorkspaceDetails,
  WorkspaceRole,
} from '@/shared/api/access-contract';
import type { RoleDraft } from '@/shared/api/access-roles-api';
import { permissionLabel } from '@/shared/api/permission-labels';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import { useAccessLoad } from '../../use-access-load';
import { RoleDelete } from './role-delete';
import { isCompleteRole, RoleForm } from './role-form';

export interface RolesPanelProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly canManage: boolean;
  readonly onChanged: () => void;
}

/** Os papéis do espaço e o que cada um permite; com `roles:manage`, cria e edita pelo catálogo de permissões. */
export function RolesPanel({
  api,
  workspace,
  canManage,
  onChanged,
}: Readonly<RolesPanelProps>) {
  const [editing, setEditing] = useState<WorkspaceRole | 'new' | null>(null);

  return (
    <>
      {canManage ? (
        <CButton
          className="mb-3"
          color="primary"
          onClick={() => setEditing('new')}
          type="button"
        >
          Novo papel
        </CButton>
      ) : (
        <p className="text-body-secondary">
          Você pode ver os papéis deste espaço, mas não alterá-los.
        </p>
      )}
      <RoleList
        api={api}
        canManage={canManage}
        onChanged={onChanged}
        onEdit={setEditing}
        roles={workspace.roles}
        workspaceId={workspace.id}
      />
      {editing !== null && (
        <RoleDialog
          api={api}
          key={editing === 'new' ? 'new' : editing.id}
          onChanged={onChanged}
          onClose={() => setEditing(null)}
          role={editing === 'new' ? null : editing}
          workspace={workspace}
        />
      )}
    </>
  );
}

interface RoleListProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
  readonly roles: readonly WorkspaceRole[];
  readonly canManage: boolean;
  readonly onEdit: (role: WorkspaceRole) => void;
  readonly onChanged: () => void;
}

function RoleList({
  api,
  workspaceId,
  roles,
  canManage,
  onEdit,
  onChanged,
}: Readonly<RoleListProps>) {
  if (roles.length === 0) {
    return <EmptyState message="Este espaço ainda não tem papéis." />;
  }
  return (
    <ul className="list-group">
      {roles.map((role) => (
        <li
          className="list-group-item d-flex justify-content-between align-items-start gap-2"
          key={role.id}
        >
          <div>
            <span className="fw-semibold d-block">{role.name}</span>
            <span className="small text-body-secondary">
              {role.permissions.map(permissionLabel).join(', ')}
            </span>
          </div>
          {canManage && (
            <div className="d-flex gap-2">
              <CButton
                aria-label={`Editar o papel ${role.name}`}
                color="secondary"
                onClick={() => onEdit(role)}
                size="sm"
                variant="outline"
              >
                Editar
              </CButton>
              <RoleDelete
                api={api}
                onDeleted={onChanged}
                role={role}
                workspaceId={workspaceId}
              />
            </div>
          )}
        </li>
      ))}
    </ul>
  );
}

interface RoleDialogProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly role: WorkspaceRole | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

const EMPTY_ROLE: RoleDraft = { name: '', permissions: [] };

function draftOf(role: WorkspaceRole | null): RoleDraft {
  if (role === null) {
    return EMPTY_ROLE;
  }
  return { name: role.name, permissions: role.permissions };
}

function RoleDialog({
  api,
  workspace,
  role,
  onClose,
  onChanged,
}: Readonly<RoleDialogProps>) {
  const toast = useToast();
  const loadCatalog = useCallback(() => api.permissions(), [api]);
  const catalog = useAccessLoad(loadCatalog);
  const [draft, setDraft] = useState<RoleDraft>(draftOf(role));
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  useFormGuard({ value: draft });
  const change = {
    workspaceId: workspace.id,
    roleId: role?.id,
    role: { ...draft, name: draft.name.trim() },
  };
  const intent = useIntentKey(change);
  const tracking = useAbandonReport({
    action: 'create_role',
    value: role === null ? draft : null,
  });

  const save = async () => {
    setSaving(true);
    setFailure(null);
    const idempotencyKey = intent.current();
    const { workspaceId, role: cleaned } = change;
    const result =
      role === null
        ? await api.createRole({ workspaceId, role: cleaned, idempotencyKey })
        : await api.updateRole({
            workspaceId,
            roleId: role.id,
            role: cleaned,
            idempotencyKey,
          });
    setSaving(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      tracking.failed();
      return;
    }
    intent.renew();
    tracking.succeeded();
    toast.success(`Papel "${result.value.name}" salvo.`);
    onClose();
    onChanged();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmDisabled={
        catalog.state.status !== 'ready' || !isCompleteRole(draft)
      }
      confirmLabel="Salvar papel"
      onCancel={onClose}
      onConfirm={save}
      title={role === null ? 'Novo papel' : `Editar o papel ${role.name}`}
      visible
    >
      {catalog.state.status === 'loading' && (
        <LoadingState label="Carregando as permissões…" rows={3} />
      )}
      {catalog.state.status === 'error' && (
        <ErrorState message={catalog.state.message} onRetry={catalog.reload} />
      )}
      {catalog.state.status === 'ready' && (
        <RoleForm
          catalog={catalog.state.value}
          draft={draft}
          onChange={setDraft}
        />
      )}
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
