'use client';

import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import {
  GROUP_KINDS,
  type GroupKind,
  type WorkspaceDetails,
  type WorkspaceGroup,
} from '@/shared/api/access-contract';
import { GROUP_KIND_LABELS } from '@/shared/api/access-group-labels';
import { EmptyState } from '@/shared/ui/states';

import { DirectoryAgents } from './directory-agents';
import {
  groupPeopleText,
  groupsOfKind,
  noneText,
  withArticle,
} from './directory-view';
import { GroupDeleteDialog } from './group-delete-dialog';
import { GroupFormDialog } from './group-form-dialog';

export interface DirectoryPanelProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly canManage: boolean;
  readonly onChanged: () => void;
}

/** O diálogo aberto no diretório: criar (sem `group`), alterar ou excluir. */
type GroupDialog =
  | { readonly kind: 'form'; readonly group: WorkspaceGroup | null }
  | { readonly kind: 'delete'; readonly group: WorkspaceGroup };

/** Os grupos, cargos e unidades do espaço e quem está em cada um; com `workspace:manage`, cria, altera e exclui. */
export function DirectoryPanel({
  api,
  workspace,
  canManage,
  onChanged,
}: Readonly<DirectoryPanelProps>) {
  const [dialog, setDialog] = useState<GroupDialog | null>(null);
  const isEmpty = workspace.groups.length === 0;
  const reread =
    dialog?.group == null
      ? null
      : (workspace.groups.find((group) => group.id === dialog.group?.id) ??
        dialog.group);

  return (
    <>
      <p className="text-body-secondary">
        Grupos, cargos e unidades dizem quem responde por uma tarefa. Eles não
        dão permissão a ninguém: isso é dos papéis.
      </p>
      {!canManage && (
        <p className="text-body-secondary">
          Você pode ver os grupos, cargos e unidades deste espaço, mas não
          alterá-los.
        </p>
      )}
      {isEmpty && (
        <EmptyState message="Nenhum grupo, cargo ou unidade.">
          {canManage && (
            <NewGroupButton
              onClick={() => setDialog({ kind: 'form', group: null })}
            />
          )}
        </EmptyState>
      )}
      {!isEmpty && canManage && (
        <div className="mb-3">
          <NewGroupButton
            onClick={() => setDialog({ kind: 'form', group: null })}
          />
        </div>
      )}
      {!isEmpty &&
        GROUP_KINDS.map((kind) => (
          <GroupSection
            canManage={canManage}
            key={kind}
            kind={kind}
            onOpen={setDialog}
            workspace={workspace}
          />
        ))}
      <DirectoryAgents api={api} workspaceId={workspace.id} />
      {dialog?.kind === 'form' && (
        <GroupFormDialog
          api={api}
          group={reread}
          onChanged={onChanged}
          onClose={() => setDialog(null)}
          workspace={workspace}
        />
      )}
      {dialog?.kind === 'delete' && reread !== null && (
        <GroupDeleteDialog
          api={api}
          group={reread}
          onChanged={onChanged}
          onClose={() => setDialog(null)}
          workspace={workspace}
        />
      )}
    </>
  );
}

interface NewGroupButtonProps {
  readonly onClick: () => void;
}

function NewGroupButton({ onClick }: Readonly<NewGroupButtonProps>) {
  return (
    <CButton color="primary" onClick={onClick} type="button">
      Novo grupo, cargo ou unidade
    </CButton>
  );
}

interface GroupSectionProps {
  readonly workspace: WorkspaceDetails;
  readonly kind: GroupKind;
  readonly canManage: boolean;
  readonly onOpen: (dialog: GroupDialog) => void;
}

function GroupSection({
  workspace,
  kind,
  canManage,
  onOpen,
}: Readonly<GroupSectionProps>) {
  const titleId = useId();
  const groups = groupsOfKind({ workspace, kind });

  return (
    <section aria-labelledby={titleId} className="mb-4">
      <h2 className="h6" id={titleId}>
        {GROUP_KIND_LABELS[kind].plural}
      </h2>
      {groups.length === 0 ? (
        <p className="small text-body-secondary mb-0">{noneText(kind)}</p>
      ) : (
        <ul className="list-group">
          {groups.map((group) => (
            <GroupItem
              canManage={canManage}
              group={group}
              key={group.id}
              onOpen={onOpen}
              workspace={workspace}
            />
          ))}
        </ul>
      )}
    </section>
  );
}

interface GroupItemProps {
  readonly workspace: WorkspaceDetails;
  readonly group: WorkspaceGroup;
  readonly canManage: boolean;
  readonly onOpen: (dialog: GroupDialog) => void;
}

function GroupItem({
  workspace,
  group,
  canManage,
  onOpen,
}: Readonly<GroupItemProps>) {
  const named = `${withArticle(group.kind)} ${group.name}`;

  return (
    <li className="list-group-item d-flex justify-content-between align-items-start gap-2">
      <div>
        <span className="fw-semibold d-block">{group.name}</span>
        <span className="small text-body-secondary">
          {groupPeopleText({ workspace, group })}
        </span>
      </div>
      {canManage && (
        <div className="d-flex gap-2">
          <CButton
            aria-label={`Editar ${named}`}
            color="secondary"
            onClick={() => onOpen({ kind: 'form', group })}
            size="sm"
            type="button"
            variant="outline"
          >
            Editar
          </CButton>
          <CButton
            aria-label={`Excluir ${named}`}
            color="danger"
            onClick={() => onOpen({ kind: 'delete', group })}
            size="sm"
            type="button"
            variant="outline"
          >
            Excluir
          </CButton>
        </div>
      )}
    </li>
  );
}
