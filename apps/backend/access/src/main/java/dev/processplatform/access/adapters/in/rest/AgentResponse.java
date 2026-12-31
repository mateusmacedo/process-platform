package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.agent.profiles.domain.model.AgentAction;

public record AgentResponse(String id, String name, String status,
    String supervisorStatus,
    AgentProfileReference profile, List<String> reads, List<String> writes,
    List<String> actions, String supervisorId, String provider, long revision)
    implements
      Revised {

  static AgentResponse of(SupervisedAgent supervised) {
    Agent agent = supervised.agent();
    return new AgentResponse(agent.id().value(), agent.name(),
        agent.status().code(),
        supervised.supervisorStatus().code(),
        AgentProfileReference.of(agent.profile()),
        agent.reads(), agent.writes(),
        agent.actions().stream().map(AgentAction::code).toList(),
        agent.supervisor().value(), agent.provider().code(), agent.version());
  }
}
