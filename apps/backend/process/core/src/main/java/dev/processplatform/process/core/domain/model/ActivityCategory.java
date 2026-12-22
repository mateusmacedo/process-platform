package dev.processplatform.process.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * A categoria de uma atividade do catálogo (ADR 0044): a requisição chama um
 * sistema e espera a resposta; a mensagem envia algo a alguém. O envio de
 * mensagem do editor só aceita a categoria mensagem.
 */
public enum ActivityCategory {
  REQUEST("request"),
  MESSAGE("message");

  private final String value;

  ActivityCategory(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A categoria do código, ou vazio para um código desconhecido. */
  public static Optional<ActivityCategory> of(String code) {
    return Arrays.stream(values())
        .filter(category -> category.value.equals(code)).findFirst();
  }
}
