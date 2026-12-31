package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.agent.profiles.domain.model.AgentAction;

/**
 * NOTE: o recorte vai no resumo porque quem desenha o processo, sem administrar
 * o workspace, precisa dele para não passar do limite do agente.
 */
public record AgentSummaryResponse(String id, String name, String status,
    String supervisorStatus,
    AgentProfileReference profile, List<String> reads, List<String> writes,
    List<String> actions) {

  static AgentSummaryResponse of(SupervisedAgent supervised) {
    Agent agent = supervised.agent();
    return new AgentSummaryResponse(agent.id().value(), agent.name(),
        agent.status().code(),
        supervised.supervisorStatus().code(),
        AgentProfileReference.of(agent.profile()),
        agent.reads(), agent.writes(),
        agent.actions().stream().map(AgentAction::code).toList());
  }
}
