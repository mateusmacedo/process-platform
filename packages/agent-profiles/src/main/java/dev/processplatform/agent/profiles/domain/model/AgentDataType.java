package dev.processplatform.agent.profiles.domain.model;

/** Os tipos de campo que um agente lê e escreve. */
public enum AgentDataType {

  TEXT("text"),
  NUMBER("number"),
  DATE("date"),
  CHOICE("choice"),
  BOOLEAN("boolean");

  private final String code;

  AgentDataType(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }
}
