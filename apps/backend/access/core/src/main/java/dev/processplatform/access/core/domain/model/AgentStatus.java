package dev.processplatform.access.core.domain.model;

import java.util.Arrays;

public enum AgentStatus {

  ACTIVE("active"),
  SUSPENDED("suspended");

  private final String code;

  AgentStatus(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }

  public static AgentStatus fromCode(String code) {
    return Arrays.stream(values()).filter(status -> status.code.equals(code))
        .findFirst().orElseThrow(() -> new IllegalStateException(
            "situação de agente desconhecida: " + code));
  }
}
