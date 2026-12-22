package dev.processplatform.process.graph.domain.model;

import java.util.Optional;

/**
 * O que a atividade faz fora da plataforma: uma requisição a um sistema ou o
 * envio de uma mensagem; o envio de mensagem só executa as de mensagem
 * (ADR 0044).
 */
public enum ActivityCategory {
  REQUEST("request"),
  MESSAGE("message");

  private final String value;

  ActivityCategory(String value) {
    this.value = value;
  }

  /** O nome gravado no catálogo. */
  public String value() {
    return value;
  }

  public static Optional<ActivityCategory> fromValue(String value) {
    for (ActivityCategory category : values()) {
      if (category.value.equals(value)) {
        return Optional.of(category);
      }
    }
    return Optional.empty();
  }
}
