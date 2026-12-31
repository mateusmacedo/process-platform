import type { WorkspaceMember } from '@/shared/api/access-contract';
import type {
  Agent,
  AgentProfile,
  AgentProvider,
  AgentStatus,
  AgentSummary,
  SupervisorStatus,
} from '@/shared/api/agent-contract';

import { chosenProfile } from './agent-draft';

export const PROVIDER_NAMES: Readonly<Record<AgentProvider, string>> = {
  anthropic: 'Anthropic',
  openai: 'OpenAI',
};

export const STATUS_NAMES: Readonly<Record<AgentStatus, string>> = {
  active: 'Ativo',
  suspended: 'Suspenso',
};

const ACTION_NAMES: ReadonlyMap<string, string> = new Map([
  ['contribute', 'Entregar o resultado para uma pessoa revisar'],
  ['request_review', 'Devolver a tarefa à equipe com um motivo'],
  ['complete', 'Concluir a tarefa'],
]);

export function actionName(action: string): string {
  return ACTION_NAMES.get(action) ?? action;
}

export function memberName(member: WorkspaceMember): string {
  return member.name || member.email || member.personId;
}

export interface AgentScopeText {
  readonly reads: string;
  readonly writes: string;
  readonly actions: string;
}

export interface AgentScope {
  readonly agent: AgentSummary;
  readonly profiles: readonly AgentProfile[];
}

/** O recorte do agente com os nomes do perfil; o que o catálogo não tem aparece pelo identificador. */
export function scopeText({ agent, profiles }: AgentScope): AgentScopeText {
  const profile = chosenProfile({ profiles, reference: agent.profile });
  const data = [...(profile?.reads ?? []), ...(profile?.writes ?? [])];
  const titles = (ids: readonly string[]) =>
    ids.map((id) => data.find((one) => one.id === id)?.title ?? id).join(', ');
  return {
    reads: titles(agent.reads),
    writes: titles(agent.writes),
    actions: agent.actions.map(actionName).join('; '),
  };
}

export interface AgentReading {
  readonly agent: Agent;
  readonly profiles: readonly AgentProfile[];
  readonly members: readonly WorkspaceMember[];
}

/** O que o cadastro tem agora, numa frase, para quem teve a gravação recusada por revisão velha. */
export function currentAgentText({
  agent,
  profiles,
  members,
}: AgentReading): string {
  const { reads, writes, actions } = scopeText({ agent, profiles });
  const supervisor = members.find(
    (member) => member.personId === agent.supervisorId,
  );
  const supervisorName = supervisor
    ? memberName(supervisor)
    : 'quem não participa mais do espaço';
  return `${agent.name}; perfil ${agent.profile.title}, versão ${agent.profile.version}; supervisora ${supervisorName}; fornecedor ${PROVIDER_NAMES[agent.provider]}; lê ${reads}; escreve ${writes}; ações: ${actions}`;
}

const NO_NEW_TASKS = 'O agente não recebe tarefa nova até';

/** O aviso de cada situação em que a supervisora não supervisiona, com o que fazer; `null` quando ela pode. */
export const SUPERVISION_WARNINGS: Readonly<
  Record<SupervisorStatus, string | null>
> = {
  active: null,
  pending: `A supervisora ainda não aceitou o convite. ${NO_NEW_TASKS} que ela o aceite ou que quem administra o espaço escolha outra pessoa.`,
  inactive: `A conta da supervisora está desativada. ${NO_NEW_TASKS} que a conta seja reativada ou que quem administra o espaço escolha outra pessoa.`,
  absent: `A supervisora não participa mais do espaço. ${NO_NEW_TASKS} que quem administra o espaço escolha outra pessoa.`,
};
