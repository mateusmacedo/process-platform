package dev.processplatform.agent.profiles.domain.port.out;

import java.util.List;
import java.util.Optional;

import dev.processplatform.agent.profiles.domain.model.AgentProfile;

/** O catálogo de perfis de agente, com todas as versões publicadas. */
public interface AgentProfiles {

  /** Em ordem de nome e de versão. */
  List<AgentProfile> all();

  default Optional<AgentProfile> find(String name, int version) {
    return all().stream()
        .filter(profile -> profile.name().equals(name)
            && profile.version() == version)
        .findFirst();
  }
}
