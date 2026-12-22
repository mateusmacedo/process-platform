package dev.processplatform.process.graph.domain.model;

/**
 * O máximo de passagens de um Laço (ADR 0041): um número inteiro de 1 a 100,
 * que a validação e o interpretador leem pela mesma regra.
 */
public final class LoopPasses {

  public static final int MIN = 1;
  public static final int MAX = 100;

  private LoopPasses() {
  }

  public static boolean isValid(Double written) {
    return Numbers.isIntegerBetween(written, MIN, MAX);
  }

  /**
   * O máximo escrito no nó, ou zero quando ele falta ou foge da regra: sem
   * máximo válido, a primeira chegada já segue pelo limite atingido.
   */
  public static int of(Double written) {
    return isValid(written) ? written.intValue() : 0;
  }
}
