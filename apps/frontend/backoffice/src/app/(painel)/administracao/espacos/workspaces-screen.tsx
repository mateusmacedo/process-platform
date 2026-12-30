'use client';

import { CButton, CFormInput, CFormLabel, CSpinner } from '@coreui/react';
import Link from 'next/link';
import { type SubmitEvent, useId, useState } from 'react';
import { useSession } from '@/core/session/session-context';
import { useFormGuard } from '@/core/session/use-form-guard';
import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import {
  ACCESS_NAME_MAX_LENGTH,
  type WorkspacesPage,
} from '@/shared/api/access-contract';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import { defaultAccessApi } from '../access-api-default';
import type { AccessLoad } from '../use-access-load';
import { workspaceHref } from './espaco/workspace-screen';
import { useWorkspaceList } from './use-workspace-list';

export interface WorkspacesScreenProps {
  readonly api?: AccessApi;
}

/** A lista dos espaços de trabalho que a pessoa pode administrar ou usar; quem administra a plataforma cria novos. */
export function WorkspacesScreen({
  api = defaultAccessApi,
}: Readonly<WorkspacesScreenProps>) {
  const session = useSession();
  const list = useWorkspaceList(api);
  const reloadAfterCreate = () => {
    list.reload();
    session.recheck?.();
  };

  return (
    <>
      {session.platformAdmin && (
        <NewWorkspaceForm api={api} onCreated={reloadAfterCreate} />
      )}
      <WorkspaceList
        busy={list.busy}
        moreFailure={list.moreFailure}
        onMore={list.loadMore}
        onRetry={list.reload}
        state={list.state}
      />
    </>
  );
}

interface WorkspaceListProps {
  readonly state: AccessLoad<WorkspacesPage>;
  readonly busy: boolean;
  readonly moreFailure: string | null;
  readonly onRetry: () => void;
  readonly onMore: () => void;
}

function WorkspaceList({
  state,
  busy,
  moreFailure,
  onRetry,
  onMore,
}: Readonly<WorkspaceListProps>) {
  useScreenReady(state.status !== 'ready');
  if (state.status === 'loading') {
    return <LoadingState label="Carregando os espaços de trabalho…" />;
  }
  if (state.status === 'error') {
    return <ErrorState busy={busy} message={state.message} onRetry={onRetry} />;
  }
  const page = state.value;
  if (page.items.length === 0 && page.nextCursor === null) {
    return <EmptyState message="Nenhum espaço de trabalho ainda." />;
  }
  return (
    <>
      <ul
        aria-busy={busy}
        aria-label="Espaços de trabalho"
        className="list-group"
      >
        {page.items.map((workspace) => (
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
      {page.nextCursor !== null && (
        <LoadMore busy={busy} failure={moreFailure} onMore={onMore} />
      )}
    </>
  );
}

interface LoadMoreProps {
  readonly busy: boolean;
  readonly failure: string | null;
  readonly onMore: () => void;
}

function LoadMore({ busy, failure, onMore }: Readonly<LoadMoreProps>) {
  return (
    <div className="mt-2">
      {failure && (
        <div className="alert alert-danger mb-2" role="alert">
          {failure}
        </div>
      )}
      <CButton
        color="secondary"
        disabled={busy}
        onClick={onMore}
        type="button"
        variant="ghost"
      >
        {busy && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
        Carregar mais
      </CButton>
    </div>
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
  useFormGuard({ value: name, pristine: '' });
  const tracking = useAbandonReport({
    action: 'create_workspace',
    value: name,
    pristine: '',
  });
  const creation = { name: name.trim() };
  const intent = useIntentKey(creation);

  const submit = async (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (creation.name === '' || saving) {
      return;
    }
    setSaving(true);
    setFailure(null);
    const result = await api.createWorkspace({
      ...creation,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      tracking.failed();
      return;
    }
    intent.renew();
    tracking.succeeded();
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
