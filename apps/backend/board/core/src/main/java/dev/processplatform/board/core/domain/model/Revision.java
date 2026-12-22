package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * Revisão gravada de um quadro, de uma coluna ou de um cartão: vira o
 * {@code ETag} e é conferida antes de gravar.
 *
 * <p>
 * NOTE: zero é a revisão de quem ainda não foi gravado. O adaptador grava só se
 * a revisão lida ainda for a gravada e devolve o item com a seguinte.
 */
public record Revision(long value) {

  public Revision {
    if (value < 0) {
      throw new IllegalArgumentException(
          "a revisão não pode ser negativa: " + value);
    }
  }

  public static Revision unsaved() {
    return new Revision(0);
  }

  public Revision next() {
    return new Revision(Math.addExact(value, 1));
  }

  /**
   * Recusa com {@code precondition_failed} a mudança feita sobre uma revisão
   * velha.
   */
  public void requireMatches(Revision expected, String subject) {
    if (value != expected.value) {
      throw BoardError.preconditionFailed(subject
          + " mudou desde a última leitura. Recarregue e tente de novo.");
    }
  }
}
