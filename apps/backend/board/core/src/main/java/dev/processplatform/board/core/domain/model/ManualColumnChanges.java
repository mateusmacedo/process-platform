package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * O que uma pessoa faz com a coluna do cartão durante a execução: muda
 * livremente ({@code allowed}, como no painel), e o próximo marco leva o
 * cartão para a coluna dele, ou não muda ({@code blocked}). O vínculo só
 * guarda a política; quem a aplica é o comando de mover.
 */
public enum ManualColumnChanges {
  ALLOWED("allowed"),
  BLOCKED("blocked");

  private final String value;

  ManualColumnChanges(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A política com esse nome; o nome desconhecido é entrada inválida. */
  public static ManualColumnChanges of(String value) {
    for (ManualColumnChanges policy : values()) {
      if (policy.value.equals(value)) {
        return policy;
      }
    }
    throw BoardError.invalidInput(
        "A mudança manual de coluna durante a execução é allowed ou blocked");
  }
}
