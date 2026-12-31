package dev.processplatform.access.core.domain.model;

import dev.processplatform.access.core.AccessError;

/**
 * A revisão que quem pede leu do registro que vai mudar.
 *
 * <p>
 * NOTE: zero é a de um registro que ainda não existe.
 */
public record ExpectedRevision(long value) {

  private static final long ABSENT = 0;

  /** O registro que o pedido espera não existir. */
  public static ExpectedRevision absent() {
    return new ExpectedRevision(ABSENT);
  }

  /**
   * Recusa a mudança de um registro que já não está nesta revisão;
   * {@code what} abre a mensagem ("O papel").
   */
  public void requireMatches(long current, String what) {
    if (current != value) {
      throw AccessError
          .preconditionFailed(what + " mudou desde a leitura; leia de novo");
    }
  }
}
