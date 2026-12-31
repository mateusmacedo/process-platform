import type { AccessApi } from '@/shared/api/access-api';
import type { AgentProfile, AgentSummary } from '@/shared/api/agent-contract';
import { type ApiResult, succeeded } from '@/shared/api/api-result';

export interface AgentsView {
  readonly agents: readonly AgentSummary[];
  readonly profiles: readonly AgentProfile[];
}

export interface AgentsViewRequest {
  readonly api: AccessApi;
  readonly workspaceId: string;
}

/** Os agentes do espaço com o catálogo de perfis. */
export async function loadAgentsView({
  api,
  workspaceId,
}: AgentsViewRequest): Promise<ApiResult<AgentsView>> {
  const [agents, profiles] = await Promise.all([
    api.agents(workspaceId),
    api.agentProfiles(),
  ]);
  if (!agents.ok) {
    return agents;
  }
  if (!profiles.ok) {
    return profiles;
  }
  return succeeded({ agents: agents.value, profiles: profiles.value });
}
