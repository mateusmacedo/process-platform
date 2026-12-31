'use client';

import { useCallback, useId } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type { AgentSummary } from '@/shared/api/agent-contract';
import { ErrorState, LoadingState } from '@/shared/ui/states';

import { AgentMark } from './agent-list';
import { useKeptLoad } from './use-kept-load';

export interface DirectoryAgentsProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
}

/** Os agentes do espaço no diretório, em lista própria: não entram em grupo, cargo ou unidade. */
export function DirectoryAgents({
  api,
  workspaceId,
}: Readonly<DirectoryAgentsProps>) {
  const titleId = useId();
  const load = useCallback(() => api.agents(workspaceId), [api, workspaceId]);
  const { value, failure, reload } = useKeptLoad(load);

  return (
    <section aria-labelledby={titleId} className="mb-4">
      <h2 className="h6" id={titleId}>
        Agentes
      </h2>
      {value === null && failure === null && (
        <LoadingState label="Carregando os agentes…" rows={2} />
      )}
      {failure !== null && <ErrorState message={failure} onRetry={reload} />}
      {value !== null && <DirectoryAgentList agents={value} />}
    </section>
  );
}

interface DirectoryAgentListProps {
  readonly agents: readonly AgentSummary[];
}

function DirectoryAgentList({ agents }: Readonly<DirectoryAgentListProps>) {
  if (agents.length === 0) {
    return <p className="small text-body-secondary mb-0">Nenhum agente.</p>;
  }
  return (
    <ul className="list-group">
      {agents.map((agent) => (
        <li className="list-group-item" key={agent.id}>
          <span className="d-flex align-items-center gap-2">
            <span className="fw-semibold">{agent.name}</span>
            <AgentMark />
          </span>
          <span className="small text-body-secondary">
            {agent.profile.title}
          </span>
        </li>
      ))}
    </ul>
  );
}
