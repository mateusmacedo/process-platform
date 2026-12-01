package dev.playground.access.core.access.domain.model;

import java.util.Objects;

/** Quem a pessoa é para o provedor de identidade: o emissor e o {@code sub}. */
public record ExternalIdentity(String issuer, String subject) {

  public ExternalIdentity {
    requireText(issuer, "issuer");
    requireText(subject, "subject");
  }

  private static void requireText(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " não pode ser vazio");
    }
  }
}
