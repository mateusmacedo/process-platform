package dev.processplatform.process.graph.domain.model;

/**
 * Números como o documento os traz: cada número é decimal, e "inteiro" é o
 * decimal sem parte fracionária.
 */
public final class Numbers {

  private Numbers() {
  }

  public static boolean isInteger(double value) {
    return Double.isFinite(value) && value == Math.rint(value);
  }

  static boolean isIntegerBetween(Double value, int min, int max) {
    return value != null && isInteger(value) && value >= min && value <= max;
  }
}
