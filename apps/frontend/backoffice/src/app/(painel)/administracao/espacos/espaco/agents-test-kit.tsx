import { fireEvent, render, screen } from '@testing-library/react';

import type { WorkspaceDetails } from '@/shared/api/access-contract';
import type {
  Agent,
  AgentProfile,
  AgentSummary,
} from '@/shared/api/agent-contract';
import { succeeded } from '@/shared/api/api-result';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import { createPanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import {
  AdminProviders,
  DIRECTORY_DETAILS,
  fakeAccessApi,
} from '../../access-test-kit';
import { WorkspaceScreen } from './workspace-screen';

export const TRIAGE: AgentProfile = {
  name: 'purpose-triage',
  version: 1,
  title: 'Triagem de finalidade',
  description: 'Identifica a finalidade de um pedido.',
  objective: 'Dizer para que o pedido serve.',
  capability: 'extraction',
  reads: [
    {
      id: 'justification',
      title: 'Justificativa',
      description: 'O texto do pedido.',
      type: 'text',
    },
  ],
  writes: [
    {
      id: 'purpose',
      title: 'Finalidade',
      description: 'Para que serve.',
      type: 'text',
    },
    {
      id: 'evidence',
      title: 'Evidência',
      description: 'O trecho que sustenta.',
      type: 'text',
      quotedFrom: 'justification',
    },
  ],
  actions: ['contribute', 'request_review', 'complete'],
};

export const BUYING_AGENT: Agent = {
  id: 'ag-1',
  name: 'Triagem de Compras',
  status: 'active',
  supervisorStatus: 'active',
  profile: {
    name: 'purpose-triage',
    version: 1,
    title: 'Triagem de finalidade',
  },
  reads: ['justification'],
  writes: ['purpose', 'evidence'],
  actions: ['contribute'],
  supervisorId: 'p-ana',
  provider: 'anthropic',
  revision: 3,
};

export const BUYING_SUMMARY: AgentSummary = {
  id: BUYING_AGENT.id,
  name: BUYING_AGENT.name,
  status: BUYING_AGENT.status,
  supervisorStatus: BUYING_AGENT.supervisorStatus,
  profile: BUYING_AGENT.profile,
  reads: BUYING_AGENT.reads,
  writes: BUYING_AGENT.writes,
  actions: BUYING_AGENT.actions,
};

type Overrides = NonNullable<Parameters<typeof fakeAccessApi>[0]>;

export interface AgentsScenario {
  readonly workspace?: WorkspaceDetails;
  readonly agents?: readonly Agent[];
  readonly overrides?: Overrides;
}

export function agentsApi({
  workspace = DIRECTORY_DETAILS,
  agents = [],
  overrides = {},
}: AgentsScenario = {}) {
  return fakeAccessApi({
    workspace: vi.fn(() => Promise.resolve(succeeded(workspace))),
    agentProfiles: vi.fn(() => Promise.resolve(succeeded([TRIAGE]))),
    agents: vi.fn(() => Promise.resolve(succeeded(agents))),
    agent: vi.fn(({ agentId }) => {
      const found = agents.find((one) => one.id === agentId) ?? BUYING_AGENT;
      return Promise.resolve(succeeded(found));
    }),
    ...overrides,
  });
}

/** Abre a aba "Agentes" da página do espaço. */
export async function openAgents(scenario: AgentsScenario = {}) {
  const api = agentsApi(scenario);
  const assistance = createFakeAssistanceApi();
  render(
    <AdminProviders>
      <PanelApiProvider value={{ ...createPanelApi(), assistance }}>
        <WorkspaceScreen api={api} />
      </PanelApiProvider>
    </AdminProviders>,
  );
  fireEvent.click(await screen.findByRole('tab', { name: 'Agentes' }));
  return api;
}

export function choose(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

export function mark(label: string) {
  fireEvent.click(screen.getByRole('checkbox', { name: label }));
}

/** Preenche um cadastro completo no diálogo aberto. */
export function fillAgent(name: string) {
  fireEvent.change(screen.getByLabelText('Nome do agente'), {
    target: { value: name },
  });
  choose('Supervisora', 'p-ana');
  choose('Fornecedor do modelo', 'openai');
  choose('Perfil', 'purpose-triage@1');
  mark('Justificativa');
  mark('Finalidade');
  mark('Evidência');
  mark('Concluir a tarefa');
}
