import { nextRevision } from '../revisions';
import { notFound, ServiceRefusal } from '../service-refusal';
import type { WorkspaceRecord } from './access-records';

const BAD_REQUEST = 400;
const CONFLICT = 409;

export type SupervisorStatus = 'active' | 'pending' | 'inactive' | 'absent';

/** O cadastro completo do agente, como o `access` o devolve (`AgentResponse`). */
export interface AgentRecord {
  readonly id: string;
  readonly name: string;
  readonly status: 'active' | 'suspended';
  readonly supervisorStatus?: SupervisorStatus;
  readonly profile: {
    readonly name: string;
    readonly version: number;
    readonly title: string;
  };
  readonly reads: readonly string[];
  readonly writes: readonly string[];
  readonly actions: readonly string[];
  readonly supervisorId: string;
  readonly provider: string;
  readonly revision: number;
}

export type AgentFields = Omit<
  AgentRecord,
  'id' | 'status' | 'supervisorStatus' | 'revision'
>;

export interface AgentSwitch {
  readonly enabled: boolean;
  readonly revision: number;
}

export interface NewAgent {
  readonly workspace: WorkspaceRecord;
  readonly fields: AgentFields;
  /** A situação, no espaço, de quem o pedido põe na supervisão. */
  readonly supervision: SupervisorStatus;
}

export interface AgentEdit extends NewAgent {
  readonly agentId: string;
}

function sameName(left: string, right: string): boolean {
  return left.trim().toLowerCase() === right.trim().toLowerCase();
}

/** Os agentes e a chave de cada espaço no `access` simulado, com as regras que a tela exercita. */
export class AgentRegistry {
  private readonly agents = new Map<string, AgentRecord[]>();
  private readonly switches = new Map<string, AgentSwitch>();
  private sequence = 0;

  list(workspaceId: string): readonly AgentRecord[] {
    const found = this.agents.get(workspaceId) ?? [];
    return [...found].sort((left, right) =>
      left.name.localeCompare(right.name),
    );
  }

  find(workspaceId: string, agentId: string): AgentRecord {
    const found = this.list(workspaceId).find((one) => one.id === agentId);
    if (found === undefined) {
      throw notFound('Agente não encontrado');
    }
    return found;
  }

  seed(workspaceId: string, agent: AgentRecord): void {
    const others = this.list(workspaceId).filter((one) => one.id !== agent.id);
    this.agents.set(workspaceId, [...others, agent]);
  }

  /** Outra pessoa alterou o agente com a tela aberta: o nome e a revisão mudam. */
  renameElsewhere(workspaceId: string, agentId: string, name: string): void {
    const current = this.find(workspaceId, agentId);
    this.seed(workspaceId, {
      ...current,
      name,
      revision: nextRevision(current),
    });
  }

  create({ workspace, fields, supervision }: NewAgent): AgentRecord {
    this.sequence += 1;
    const id = `agent-${this.sequence}`;
    this.admit({ workspace, fields, supervision, agentId: id });
    const agent = {
      ...fields,
      id,
      status: 'active' as const,
      revision: 1,
    };
    this.seed(workspace.id, agent);
    return agent;
  }

  update(edit: AgentEdit): AgentRecord {
    const { workspace, fields, agentId } = edit;
    const current = this.find(workspace.id, agentId);
    this.admit(edit);
    const agent = {
      ...current,
      ...fields,
      revision: nextRevision(current),
    };
    this.seed(workspace.id, agent);
    return agent;
  }

  /** Os nomes dos agentes que a pessoa supervisiona no espaço. */
  supervisedBy(workspaceId: string, personId: string): readonly string[] {
    return this.list(workspaceId)
      .filter((agent) => agent.supervisorId === personId)
      .map((agent) => agent.name);
  }

  switchOf(workspaceId: string): AgentSwitch {
    return this.switches.get(workspaceId) ?? { enabled: false, revision: 0 };
  }

  changeSwitch(workspaceId: string, enabled: boolean): AgentSwitch {
    const revision = this.switchOf(workspaceId).revision + 1;
    const changed = { enabled, revision };
    this.switches.set(workspaceId, changed);
    return changed;
  }

  private admit(edit: AgentEdit): void {
    const { workspace, fields, supervision, agentId } = edit;
    const taken = this.list(workspace.id).some(
      (one) => one.id !== agentId && sameName(one.name, fields.name),
    );
    if (taken) {
      throw new ServiceRefusal({
        status: CONFLICT,
        code: 'agent_name_taken',
        message: 'Outro agente do espaço já tem esse nome',
      });
    }
    if (supervision !== 'active') {
      const message = 'A supervisora precisa ser membro ativo do espaço';
      throw new ServiceRefusal({
        status: BAD_REQUEST,
        code: 'invalid_input',
        message,
        details: { fields: [{ name: 'supervisorId', message }] },
      });
    }
  }
}
