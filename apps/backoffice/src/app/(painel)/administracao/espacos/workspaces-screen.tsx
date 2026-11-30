'use client';

import { CButton, CFormInput, CFormLabel, CSpinner } from '@coreui/react';
import Link from 'next/link';
import { type FormEvent, useCallback, useId, useState } from 'react';

import { useSession } from '@/core/session/session-context';
import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import {
  ACCESS_NAME_MAX_LENGTH,
  type WorkspaceSummary,
} from '@/shared/api/access-contract';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';

import { defaultAccessApi } from '../access-api-default';
import { type AccessLoad, useAccessLoad } from '../use-access-load';
import { workspaceHref } from './espaco/workspace-screen';

export interface WorkspacesScreenProps {
  readonly api?: AccessApi;
}

/** A lista dos espaços de trabalho que a pessoa pode administrar ou usar; quem administra a plataforma cria novos. */
export function WorkspacesScreen({
  api = defaultAccessApi,
}: Readonly<WorkspacesScreenProps>) {
  const session = useSession();
  const loadWorkspaces = useCallback(() => api.workspaces(), [api]);
  const { state, reload } = useAccessLoad(loadWorkspaces);

  return (
    <>
      {session.platformAdmin && (
        <NewWorkspaceForm api={api} onCreated={reload} />
      )}
      <WorkspaceList state={state} onRetry={reload} />
    </>
  );
}

interface WorkspaceListProps {
  readonly state: AccessLoad<readonly WorkspaceSummary[]>;
  readonly onRetry: () => void;
}

function WorkspaceList({ state, onRetry }: Readonly<WorkspaceListProps>) {
  if (state.status === 'loading') {
    return <LoadingState label="Carregando os espaços de trabalho…" />;
  }
  if (state.status === 'error') {
    return <ErrorState message={state.message} onRetry={onRetry} />;
  }
  if (state.value.length === 0) {
    return <EmptyState message="Nenhum espaço de trabalho ainda." />;
  }
  return (
    <ul className="list-group">
      {state.value.map((workspace) => (
        <li
          className="list-group-item d-flex justify-content-between align-items-center"
          key={workspace.id}
        >
          <Link href={workspaceHref(workspace.id)}>{workspace.name}</Link>
          <span className="small text-body-secondary">
            {permissionCount(workspace.permissions.length)}
          </span>
        </li>
      ))}
    </ul>
  );
}

function permissionCount(count: number): string {
  if (count === 1) {
    return '1 permissão sua';
  }
  return `${count} permissões suas`;
}

interface NewWorkspaceFormProps {
  readonly api: AccessApi;
  readonly onCreated: () => void;
}

function NewWorkspaceForm({ api, onCreated }: Readonly<NewWorkspaceFormProps>) {
  const inputId = useId();
  const toast = useToast();
  const [name, setName] = useState('');
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = name.trim();
    if (trimmed === '' || saving) {
      return;
    }
    setSaving(true);
    setFailure(null);
    const result = await api.createWorkspace(trimmed);
    setSaving(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    setName('');
    toast.success(`Espaço "${result.value.name}" criado.`);
    onCreated();
  };

  return (
    <form className="mb-4" onSubmit={submit}>
      <CFormLabel htmlFor={inputId}>Novo espaço de trabalho</CFormLabel>
      <div className="d-flex gap-2">
        <CFormInput
          id={inputId}
          maxLength={ACCESS_NAME_MAX_LENGTH}
          onChange={(event) => setName(event.target.value)}
          placeholder="Nome do espaço"
          value={name}
        />
        <CButton
          color="primary"
          disabled={saving || name.trim() === ''}
          type="submit"
        >
          {saving && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
          Criar
        </CButton>
      </div>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </form>
  );
}
