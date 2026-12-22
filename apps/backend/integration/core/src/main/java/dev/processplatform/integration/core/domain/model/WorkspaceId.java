package dev.processplatform.integration.core.domain.model;

/** O workspace a que pertence cada dado do serviço (ADR 0033). */
public record WorkspaceId(String value) {

  public WorkspaceId {
    value = Identifier.of(value, "o workspace");
  }
}
