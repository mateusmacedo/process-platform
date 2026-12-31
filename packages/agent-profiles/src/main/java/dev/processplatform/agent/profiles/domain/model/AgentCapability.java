package dev.processplatform.agent.profiles.domain.model;

/** O que o executor sabe fazer com um perfil. */
public enum AgentCapability {

  EXTRACTION("extraction");

  private final String code;

  AgentCapability(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }
}
