'use client';

import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useCallback, useId, useState } from 'react';
import type { AccessApi } from '@/shared/api/access-api';
import type { WorkspaceDetails } from '@/shared/api/access-contract';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { defaultAccessApi } from '../../access-api-default';
import { useAccessLoad } from '../../use-access-load';
import { AgentsPanel } from './agents-panel';
import { AssistanceCard } from './assistance-card';
import { DirectoryPanel } from './directory-panel';
import { MembersPanel } from './members-panel';
import { RolesPanel } from './roles-panel';
import { WorkspaceDelete } from './workspace-delete';
import { WorkspaceRename } from './workspace-rename';

export interface WorkspaceScreenProps {
  readonly api?: AccessApi;
}

type Tab = 'members' | 'roles' | 'directory' | 'agents';

const TAB_LABELS: Readonly<Record<Tab, string>> = {
  members: 'Membros',
  roles: 'Papéis',
  directory: 'Diretório',
  agents: 'Agentes',
};

const TABS: readonly Tab[] = ['members', 'roles', 'directory', 'agents'];

/** O endereço da página de um espaço; o `id` vai na query. */
export function workspaceHref(workspaceId: string): string {
  return `/administracao/espacos/espaco?id=${encodeURIComponent(workspaceId)}`;
}

function useWorkspaceId(): string {
  return useSearchParams().get('id') ?? '';
}

/** Um espaço de trabalho: quem participa, com quais papéis, o que cada papel permite e o diretório de quem responde. */
export function WorkspaceScreen({
  api = defaultAccessApi,
}: Readonly<WorkspaceScreenProps>) {
  const workspaceId = useWorkspaceId();
  if (workspaceId === '') {
    return <MissingWorkspace />;
  }
  return <LoadedWorkspace api={api} workspaceId={workspaceId} />;
}

interface LoadedWorkspaceProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
}

function LoadedWorkspace({ api, workspaceId }: Readonly<LoadedWorkspaceProps>) {
  const loadWorkspace = useCallback(
    () => api.workspace(workspaceId),
    [api, workspaceId],
  );
  const { state, reload } = useAccessLoad(loadWorkspace);

  useScreenReady(state.status !== 'ready');
  if (state.status === 'loading') {
    return <LoadingState label="Carregando o espaço de trabalho…" />;
  }
  if (state.status === 'error') {
    return (
      <>
        <BackLink />
        <ErrorState message={state.message} onRetry={reload} />
      </>
    );
  }
  return <WorkspaceTabs api={api} onChanged={reload} workspace={state.value} />;
}

function MissingWorkspace() {
  return (
    <>
      <BackLink />
      <EmptyState message="Nenhum espaço de trabalho foi escolhido." />
    </>
  );
}

function BackLink() {
  return (
    <Link className="small" href="/administracao/espacos">
      Voltar aos espaços de trabalho
    </Link>
  );
}

interface WorkspaceTabsProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly onChanged: () => void;
}

function WorkspaceTabs({
  api,
  workspace,
  onChanged,
}: Readonly<WorkspaceTabsProps>) {
  const [tab, setTab] = useState<Tab>('members');
  const baseId = useId();
  const tabId = (which: Tab) => `${baseId}-tab-${which}`;
  const panelId = (which: Tab) => `${baseId}-panel-${which}`;
  const can = (permission: string) =>
    workspace.permissions.includes(permission);

  return (
    <>
      <BackLink />
      <div className="d-flex align-items-center gap-3 mt-2 mb-2">
        <h1 className="h4 mb-0">{workspace.name}</h1>
        {can('workspace:manage') && (
          <>
            <WorkspaceRename
              api={api}
              name={workspace.name}
              onChanged={onChanged}
              revision={workspace.revision}
              workspaceId={workspace.id}
            />
            <WorkspaceDelete
              api={api}
              name={workspace.name}
              onChanged={onChanged}
              revision={workspace.revision}
              workspaceId={workspace.id}
            />
          </>
        )}
      </div>
      {can('workspace:manage') && (
        <AssistanceCard key={workspace.id} workspaceId={workspace.id} />
      )}
      <div className="nav nav-tabs mb-3" role="tablist">
        {TABS.map((which) => (
          <button
            aria-controls={panelId(which)}
            aria-selected={tab === which}
            className={tab === which ? 'nav-link active' : 'nav-link'}
            id={tabId(which)}
            key={which}
            onClick={() => setTab(which)}
            role="tab"
            type="button"
          >
            {TAB_LABELS[which]}
          </button>
        ))}
      </div>
      <div aria-labelledby={tabId(tab)} id={panelId(tab)} role="tabpanel">
        <TabContent
          api={api}
          can={can}
          onChanged={onChanged}
          tab={tab}
          workspace={workspace}
        />
      </div>
    </>
  );
}

interface TabContentProps extends WorkspaceTabsProps {
  readonly tab: Tab;
  readonly can: (permission: string) => boolean;
}

function TabContent({
  api,
  can,
  onChanged,
  tab,
  workspace,
}: Readonly<TabContentProps>) {
  if (tab === 'roles') {
    return (
      <RolesPanel
        api={api}
        canManage={can('roles:manage')}
        onChanged={onChanged}
        workspace={workspace}
      />
    );
  }
  if (tab === 'directory') {
    return (
      <DirectoryPanel
        api={api}
        canManage={can('workspace:manage')}
        onChanged={onChanged}
        workspace={workspace}
      />
    );
  }
  if (tab === 'agents') {
    return (
      <AgentsPanel
        api={api}
        canManage={can('workspace:manage')}
        onChanged={onChanged}
        workspace={workspace}
      />
    );
  }
  return (
    <MembersPanel
      api={api}
      canManage={can('members:manage')}
      canManageAttributes={can('workspace:manage')}
      onChanged={onChanged}
      workspace={workspace}
    />
  );
}
