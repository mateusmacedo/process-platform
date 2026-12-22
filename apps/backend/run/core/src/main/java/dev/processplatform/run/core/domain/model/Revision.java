package dev.processplatform.run.core.domain.model;

/**
 * Revisão gravada da execução, conferida antes de gravar.
 *
 * <p>
 * NOTE: zero é a revisão de quem ainda não foi gravado. O adaptador grava só se
 * a revisão lida ainda for a gravada e devolve a execução com a seguinte.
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
}
