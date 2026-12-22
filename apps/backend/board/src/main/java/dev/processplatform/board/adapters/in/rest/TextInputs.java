package dev.processplatform.board.adapters.in.rest;

/** As expressões dos textos que chegam no corpo do pedido. */
final class TextInputs {

  /**
   * O texto opcional de uma mudança: se vier, fica numa linha e tem ao menos
   * um caractere fora de {@code \s}.
   *
   * <p>
   * WHY: cada repetição é seguida de um caractere que ela não aceita, para a
   * validação não retroceder de forma super-linear, e sem quantificador
   * possessivo, porque a expressão vai para o OpenAPI gerado e o e2e a compila
   * em JavaScript. NOTE: U+0085, U+2028 e U+2029 ficam fora de {@code \s} e do
   * {@code .}; o texto pode ter um deles, que conta como o caractere visível,
   * e não dois.
   */
  static final String NOT_BLANK = "[ \\t\\x0B\\f]*[^\\s\\u0085\\u2028\\u2029].*"
      + "|.*[\\u0085\\u2028\\u2029].*";

  private TextInputs() {
  }
}
