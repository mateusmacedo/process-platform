package dev.processplatform.board.core.application.service;

import java.util.Objects;

/**
 * O que o {@code board} fez com uma mensagem da fila de entrada: aplicou o
 * efeito, recusou pela regra do quadro (com o código dela) ou não tinha nada a
 * fazer (com o motivo, para o log).
 */
public record Handling(Kind kind, String detail) {

  public enum Kind {
    APPLIED,
    REFUSED,
    IGNORED
  }

  public Handling {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(detail, "detail");
  }

  static Handling applied(String detail) {
    return new Handling(Kind.APPLIED, detail);
  }

  static Handling refused(String code) {
    return new Handling(Kind.REFUSED, code);
  }

  static Handling ignored(String reason) {
    return new Handling(Kind.IGNORED, reason);
  }
}
