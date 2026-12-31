import { call, type Keyed, segment } from './access-routes';
import {
  type Agent,
  type AgentOperators,
  type AgentProfile,
  type AgentRegistration,
  type AgentSummary,
  toAgent,
  toAgentOperators,
  toAgentProfiles,
  toAgentSummaries,
} from './agent-contract';
import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

export interface AgentLocation {
  readonly workspaceId: string;
  readonly agentId: string;
}

export interface AgentCreation extends Keyed {
  readonly workspaceId: string;
  readonly registration: AgentRegistration;
}

export interface AgentChange extends AgentCreation {
  readonly agentId: string;
  readonly revision: number;
}

export interface AgentOperatorsChange extends Keyed {
  readonly workspaceId: string;
  readonly enabled: boolean;
  /** A revisão lida; `0` na primeira gravação. */
  readonly revision: number;
}

/**
 * Os agentes operadores do espaço. Quem participa lê a lista e a chave; o cadastro completo e as gravações pedem
 * `workspace:manage`.
 */
export interface AccessAgentsApi {
  readonly agentProfiles: () => Promise<ApiResult<readonly AgentProfile[]>>;
  readonly agents: (
    workspaceId: string,
  ) => Promise<ApiResult<readonly AgentSummary[]>>;
  readonly agent: (location: AgentLocation) => Promise<ApiResult<Agent>>;
  readonly createAgent: (creation: AgentCreation) => Promise<ApiResult<Agent>>;
  readonly updateAgent: (change: AgentChange) => Promise<ApiResult<Agent>>;
  readonly agentOperators: (
    workspaceId: string,
  ) => Promise<ApiResult<AgentOperators>>;
  readonly changeAgentOperators: (
    change: AgentOperatorsChange,
  ) => Promise<ApiResult<AgentOperators>>;
}

function workspacePath(workspaceId: string): string {
  return `/workspaces/${segment(workspaceId)}`;
}

function agentPath({ workspaceId, agentId }: AgentLocation): string {
  return `${workspacePath(workspaceId)}/agents/${segment(agentId)}`;
}

export function createAccessAgentsApi(client: HttpClient): AccessAgentsApi {
  return {
    agentProfiles: () =>
      call({
        client,
        request: { method: 'GET', path: '/agent-profiles' },
        read: toAgentProfiles,
      }),
    agents: (workspaceId) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${workspacePath(workspaceId)}/agents`,
        },
        read: toAgentSummaries,
      }),
    agent: (location) =>
      call({
        client,
        request: { method: 'GET', path: agentPath(location) },
        read: toAgent,
      }),
    createAgent: ({ workspaceId, registration, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          idempotencyKey,
          path: `${workspacePath(workspaceId)}/agents`,
          body: registration,
        },
        read: toAgent,
      }),
    updateAgent: ({ registration, revision, idempotencyKey, ...location }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          ifMatch: revision,
          path: agentPath(location),
          body: registration,
        },
        read: toAgent,
      }),
    agentOperators: (workspaceId) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${workspacePath(workspaceId)}/agent-operators`,
        },
        read: toAgentOperators,
      }),
    changeAgentOperators: ({
      workspaceId,
      enabled,
      revision,
      idempotencyKey,
    }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          ifMatch: revision,
          path: `${workspacePath(workspaceId)}/agent-operators`,
          body: { enabled },
        },
        read: toAgentOperators,
      }),
  };
}
