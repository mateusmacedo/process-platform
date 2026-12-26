package dev.processplatform.process.graph.domain.model;

/**
 * Quantos itens de um "para cada" ficam abertos ao mesmo tempo (ADR 0041):
 * um número inteiro de 1 a 100, que a validação e o interpretador leem pela
 * mesma regra.
 */
public final class ConcurrentItems {

  public static final int MIN = 1;
  public static final int MAX = 100;

  private ConcurrentItems() {
  }

  public static boolean isValid(Double written) {
    return Numbers.isIntegerBetween(written, MIN, MAX);
  }

  /**
   * O teto escrito no nó, ou um quando ele falta ou foge da regra: sem teto
   * válido, os itens abrem um de cada vez.
   */
  public static int of(Double written) {
    return isValid(written) ? written.intValue() : MIN;
  }
}
