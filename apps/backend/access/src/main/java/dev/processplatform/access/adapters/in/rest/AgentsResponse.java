package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.SupervisedAgent;

public record AgentsResponse(List<AgentSummaryResponse> items) {

  static AgentsResponse of(List<SupervisedAgent> agents) {
    return new AgentsResponse(
        agents.stream().map(AgentSummaryResponse::of).toList());
  }
}
