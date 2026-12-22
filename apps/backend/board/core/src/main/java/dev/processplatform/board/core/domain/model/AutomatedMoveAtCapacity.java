package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * O que o movimento por marco faz quando a coluna do marco está cheia pelo
 * limite rígido (ADR 0042): espera a vaga ({@code wait}) ou passa do limite
 * ({@code exceed}, o comportamento anterior e o padrão das versões gravadas
 * sem a opção). O limite flexível e as políticas do quadro não mudam.
 */
public enum AutomatedMoveAtCapacity {
  WAIT("wait"),
  EXCEED("exceed");

  private final String value;

  AutomatedMoveAtCapacity(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A opção com esse nome; o nome desconhecido é entrada inválida. */
  public static AutomatedMoveAtCapacity of(String value) {
    for (AutomatedMoveAtCapacity option : values()) {
      if (option.value.equals(value)) {
        return option;
      }
    }
    throw BoardError.invalidInput(
        "O movimento por marco na coluna cheia é wait ou exceed");
  }
}
