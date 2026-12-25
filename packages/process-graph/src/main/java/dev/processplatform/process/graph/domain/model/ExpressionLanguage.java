package dev.processplatform.process.graph.domain.model;

/**
 * A linguagem de uma expressão declarada, que o BPMN deixa trocar em cada uma
 * ({@code FormalExpression.language}); sem ela, vale {@link #CEL}, e o nome
 * curto {@code cel} é o mesmo.
 */
final class ExpressionLanguage {

  /** O URI da CEL no dialeto da plataforma (ADR 0019). */
  static final String CEL = "urn:process-platform:expression:cel";

  private static final String CEL_SHORT_NAME = "cel";

  private ExpressionLanguage() {
  }

  static String normalized(String written) {
    return CEL_SHORT_NAME.equals(written) ? CEL : written;
  }

  static boolean isCel(String language) {
    return language == null || CEL.equals(language);
  }
}
