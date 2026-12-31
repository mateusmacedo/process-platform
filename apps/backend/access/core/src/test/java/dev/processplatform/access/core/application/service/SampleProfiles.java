package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Optional;

import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.agent.profiles.domain.model.AgentCapability;
import dev.processplatform.agent.profiles.domain.model.AgentData;
import dev.processplatform.agent.profiles.domain.model.AgentDataType;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;
import dev.processplatform.agent.profiles.domain.model.AgentReturnReason;
import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;

/** Um catálogo com dois dados lidos, para a citação ter de onde faltar. */
class SampleProfiles implements AgentProfiles {

  static final String NAME = "triage";

  @Override
  public List<AgentProfile> all() {
    return List.of(new AgentProfile(NAME, 1, "Triagem", "Triar pedidos.",
        AgentCapability.EXTRACTION, "Triar.", List.of("Triar."),
        List.of(data("reason", Optional.empty()),
            data("note", Optional.empty())),
        List.of(data("purpose", Optional.empty()),
            data("evidence", Optional.of("reason"))),
        List.of(AgentAction.CONTRIBUTE, AgentAction.COMPLETE),
        List.of(new AgentReturnReason("unclear", "Sem clareza"))));
  }

  private static AgentData data(String id, Optional<String> quotedFrom) {
    return new AgentData(id, id, id, AgentDataType.TEXT, quotedFrom);
  }
}
