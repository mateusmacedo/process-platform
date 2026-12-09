package dev.playground.process.core.domain.model;

/**
 * Números como o documento os traz: todo número é decimal, e "inteiro" é o
 * decimal sem parte fracionária.
 */
final class Numbers {

  private Numbers() {
  }

  static boolean isInteger(double value) {
    return Double.isFinite(value) && value == Math.rint(value);
  }

  static boolean isIntegerBetween(Double value, int min, int max) {
    return value != null && isInteger(value) && value >= min && value <= max;
  }
}
