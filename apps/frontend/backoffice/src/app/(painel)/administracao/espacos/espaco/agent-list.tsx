'use client';

import { CBadge, CButton } from '@coreui/react';

import type { AgentProfile, AgentSummary } from '@/shared/api/agent-contract';

import { STATUS_NAMES, SUPERVISION_WARNINGS, scopeText } from './agent-texts';

export interface AgentListProps {
  readonly agents: readonly AgentSummary[];
  readonly profiles: readonly AgentProfile[];
  /** Sem ele, a lista é só leitura. */
  readonly onEdit?: (agentId: string) => void;
}

/** O indicador de que o participante é um agente, em texto. */
export function AgentMark() {
  return (
    <CBadge color="info" textBgColor="info">
      IA
    </CBadge>
  );
}

export function AgentList({
  agents,
  profiles,
  onEdit,
}: Readonly<AgentListProps>) {
  return (
    <ul aria-label="Agentes do espaço" className="list-group">
      {agents.map((agent) => (
        <AgentItem
          agent={agent}
          key={agent.id}
          onEdit={onEdit}
          profiles={profiles}
        />
      ))}
    </ul>
  );
}

interface AgentItemProps {
  readonly agent: AgentSummary;
  readonly profiles: readonly AgentProfile[];
  readonly onEdit?: (agentId: string) => void;
}

function AgentItem({ agent, profiles, onEdit }: Readonly<AgentItemProps>) {
  const scope = scopeText({ agent, profiles });
  const warning = SUPERVISION_WARNINGS[agent.supervisorStatus];

  return (
    <li className="list-group-item d-flex justify-content-between align-items-start gap-2">
      <div>
        <span className="d-flex align-items-center gap-2">
          <span className="fw-semibold">{agent.name}</span>
          <AgentMark />
          <span className="small text-body-secondary">
            {STATUS_NAMES[agent.status]}
          </span>
        </span>
        <span className="small text-body-secondary d-block">
          Perfil {agent.profile.title}, versão {agent.profile.version}
        </span>
        <span className="small text-body-secondary d-block">
          Lê: {scope.reads}. Escreve: {scope.writes}.
        </span>
        <span className="small text-body-secondary d-block">
          Ações: {scope.actions}.
        </span>
        {warning !== null && (
          <span className="small text-warning-emphasis d-block mt-1">
            Atenção: {warning}
          </span>
        )}
      </div>
      {onEdit !== undefined && (
        <CButton
          aria-label={`Editar o agente ${agent.name}`}
          color="secondary"
          onClick={() => onEdit(agent.id)}
          size="sm"
          type="button"
          variant="outline"
        >
          Editar
        </CButton>
      )}
    </li>
  );
}
