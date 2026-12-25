package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * Como terminou a disputa de uma gravação: outro pedido mudou o mesmo dado
 * entre a leitura e a escrita, e o comando leu de novo e repetiu. São as
 * tentativas feitas, com a primeira, e se o comando desistiu na última.
 */
public record WriteDispute(WriteSubject subject, int attempts,
    boolean gaveUp) {

  public WriteDispute {
    Objects.requireNonNull(subject, "subject");
  }
}
