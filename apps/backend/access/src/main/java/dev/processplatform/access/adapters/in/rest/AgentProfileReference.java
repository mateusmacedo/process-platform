package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.domain.model.AgentProfileChoice;

public record AgentProfileReference(String name, int version, String title) {

  static AgentProfileReference of(AgentProfileChoice profile) {
    return new AgentProfileReference(profile.name(), profile.version(),
        profile.title());
  }
}
