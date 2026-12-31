package dev.processplatform.agent.profiles.domain.model;

/** O que um agente faz com a tarefa que recebe (ADR 0067). */
public enum AgentAction {

  CONTRIBUTE("contribute"),
  REQUEST_REVIEW("request_review"),
  COMPLETE("complete");

  private final String code;

  AgentAction(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }
}
