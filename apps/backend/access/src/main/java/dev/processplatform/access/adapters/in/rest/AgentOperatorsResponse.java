package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.domain.model.AgentOperators;

public record AgentOperatorsResponse(boolean enabled, long revision)
    implements
      Revised {

  static AgentOperatorsResponse of(AgentOperators settings) {
    return new AgentOperatorsResponse(settings.enabled(), settings.version());
  }
}
