package dev.processplatform.agent.profiles.domain.model;

import java.util.List;

/** Uma versão imutável de um perfil funcional de agente (ADR 0067). */
public record AgentProfile(
    String name,
    int version,
    String title,
    String description,
    AgentCapability capability,
    String objective,
    List<String> instructions,
    List<AgentData> reads,
    List<AgentData> writes,
    List<AgentAction> actions,
    List<AgentReturnReason> returnReasons) {

  public AgentProfile {
    instructions = List.copyOf(instructions);
    reads = List.copyOf(reads);
    writes = List.copyOf(writes);
    actions = List.copyOf(actions);
    returnReasons = List.copyOf(returnReasons);
  }

  public String key() {
    return name + ".v" + version;
  }
}
