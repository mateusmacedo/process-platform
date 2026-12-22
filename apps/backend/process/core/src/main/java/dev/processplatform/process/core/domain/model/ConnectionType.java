package dev.processplatform.process.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * O tipo de uma conexão do workspace, que diz que atividades a usam
 * ({@code connectionType} do catálogo, ADR 0044).
 */
public enum ConnectionType {
  HTTP("http"),
  EMAIL("email");

  private final String value;

  ConnectionType(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** O tipo do código, ou vazio para um código desconhecido. */
  public static Optional<ConnectionType> of(String code) {
    return Arrays.stream(values()).filter(type -> type.value.equals(code))
        .findFirst();
  }
}
