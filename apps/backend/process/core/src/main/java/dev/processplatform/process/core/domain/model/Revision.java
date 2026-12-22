package dev.processplatform.process.core.domain.model;

import dev.processplatform.process.core.ProcessError;

/**
 * Revisão gravada da definição de processo: vira o {@code ETag} e é conferida
 * antes de gravar.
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

  /** Recusa com {@code precondition_failed} a mudança sobre revisão velha. */
  public void requireMatches(Revision expected) {
    if (value != expected.value) {
      throw ProcessError.preconditionFailed("O processo mudou desde a última "
          + "leitura. Recarregue e tente de novo.");
    }
  }
}
