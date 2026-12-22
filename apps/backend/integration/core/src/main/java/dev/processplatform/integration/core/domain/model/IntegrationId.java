package dev.processplatform.integration.core.domain.model;

/** O identificador de uma integração de entrada dentro do workspace. */
public record IntegrationId(String value) {

  public IntegrationId {
    value = Identifier.of(value, "a integração");
  }
}
