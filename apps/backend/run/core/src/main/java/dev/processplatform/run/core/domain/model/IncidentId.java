package dev.processplatform.run.core.domain.model;

/** O id do incidente na execução ({@code incident-<n>}, ADR 0043). */
public record IncidentId(String value) {

  public IncidentId {
    Texts.require(value, "o id do incidente");
  }
}
