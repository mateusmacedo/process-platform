'use client';

import { CButton } from '@coreui/react';
import { useCallback, useState } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type { WorkspaceDetails } from '@/shared/api/access-contract';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { EditAgentDialog, NewAgentDialog } from './agent-dialog';
import { AgentList } from './agent-list';
import { AgentOperatorsCard } from './agent-operators-card';
import { type AgentsView, loadAgentsView } from './agents-view';
import { useKeptLoad } from './use-kept-load';

export interface AgentsPanelProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly canManage: boolean;
  readonly onChanged: () => void;
}

/** O diálogo aberto: cadastrar (sem `agentId`) ou alterar. */
interface AgentDialogChoice {
  readonly agentId: string | null;
}

/** Os agentes operadores do espaço: a chave do recurso, a lista e, com `workspace:manage`, o cadastro e a edição. */
export function AgentsPanel({
  api,
  workspace,
  canManage,
  onChanged,
}: Readonly<AgentsPanelProps>) {
  const workspaceId = workspace.id;
  const loadOperators = useCallback(
    () => api.agentOperators(workspaceId),
    [api, workspaceId],
  );
  const loadView = useCallback(
    () => loadAgentsView({ api, workspaceId }),
    [api, workspaceId],
  );
  const operators = useKeptLoad(loadOperators);
  const view = useKeptLoad(loadView);
  const [dialog, setDialog] = useState<AgentDialogChoice | null>(null);
  const dialogProps = {
    api,
    workspace,
    profiles: view.value?.profiles ?? [],
    onClose: () => setDialog(null),
    onSaved: view.reload,
    onStale: () => {
      view.reload();
      onChanged();
    },
  };

  return (
    <>
      <p className="text-body-secondary">
        Um agente é um participante do espaço que usa um modelo de linguagem
        para fazer etapas de processo, sob a supervisão de uma pessoa. Ele não é
        membro: não tem papel nem permissão.
      </p>
      {!canManage && (
        <p className="text-body-secondary">
          Você pode ver os agentes deste espaço, mas não cadastrá-los nem
          alterá-los.
        </p>
      )}
      <AgentOperatorsCard
        agentCount={view.value?.agents.length ?? 0}
        api={api}
        canManage={canManage}
        operators={operators}
        workspaceId={workspaceId}
      />
      {view.value === null && view.failure === null && (
        <LoadingState label="Carregando os agentes…" />
      )}
      {view.failure !== null && (
        <ErrorState message={view.failure} onRetry={view.reload} />
      )}
      {view.value !== null && (
        <AgentsSection
          canManage={canManage}
          onOpen={setDialog}
          view={view.value}
        />
      )}
      {dialog !== null && dialog.agentId === null && (
        <NewAgentDialog {...dialogProps} />
      )}
      {dialog !== null && dialog.agentId !== null && (
        <EditAgentDialog {...dialogProps} agentId={dialog.agentId} />
      )}
    </>
  );
}

interface AgentsSectionProps {
  readonly view: AgentsView;
  readonly canManage: boolean;
  readonly onOpen: (dialog: AgentDialogChoice) => void;
}

function AgentsSection({
  view,
  canManage,
  onOpen,
}: Readonly<AgentsSectionProps>) {
  const register = canManage && (
    <CButton
      color="primary"
      onClick={() => onOpen({ agentId: null })}
      type="button"
    >
      Cadastrar agente
    </CButton>
  );

  if (view.agents.length === 0) {
    return (
      <EmptyState message="Nenhum agente cadastrado.">{register}</EmptyState>
    );
  }
  return (
    <>
      {canManage && <div className="mb-3">{register}</div>}
      <AgentList
        agents={view.agents}
        onEdit={canManage ? (agentId) => onOpen({ agentId }) : undefined}
        profiles={view.profiles}
      />
    </>
  );
}
