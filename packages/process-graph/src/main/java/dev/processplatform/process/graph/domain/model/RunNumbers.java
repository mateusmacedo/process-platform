package dev.processplatform.process.graph.domain.model;

import java.math.BigDecimal;

/**
 * Número como texto, do jeito que o painel o escreve ({@code String(valor)}
 * do JavaScript): sem {@code .0} no inteiro, com o menor número de dígitos
 * que identifica o valor e em notação científica fora da faixa de
 * {@code 1e-6} a {@code 1e21}.
 */
final class RunNumbers {

  private static final double SMALLEST_PLAIN = 1e-6;
  private static final double LARGEST_PLAIN = 1e21;

  private RunNumbers() {
  }

  static String text(double value) {
    if (value == 0) {
      return "0";
    }
    BigDecimal decimal = new BigDecimal(Double.toString(value))
        .stripTrailingZeros();
    double size = Math.abs(value);
    if (size >= SMALLEST_PLAIN && size < LARGEST_PLAIN) {
      return decimal.toPlainString();
    }
    return scientific(decimal);
  }

  /** {@code 1.5e+21}, {@code -2e-7}: os dígitos e o expoente com sinal. */
  private static String scientific(BigDecimal decimal) {
    String digits = decimal.unscaledValue().abs().toString();
    int exponent = digits.length() - 1 - decimal.scale();
    String mantissa = digits.length() == 1
        ? digits
        : digits.charAt(0) + "." + digits.substring(1);
    String sign = decimal.signum() < 0 ? "-" : "";
    String exponentSign = exponent < 0 ? "-" : "+";
    return sign + mantissa + "e" + exponentSign + Math.abs(exponent);
  }
}
