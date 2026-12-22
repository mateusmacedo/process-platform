package dev.processplatform.integration.core.domain.model;

/** O identificador de uma inscrição de webhook dentro do workspace. */
public record WebhookId(String value) {

  public WebhookId {
    value = Identifier.of(value, "a inscrição");
  }
}
