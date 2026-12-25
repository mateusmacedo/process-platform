package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Como tirar o valor de uma propriedade de correlação da carga de uma mensagem,
 * o {@code CorrelationPropertyRetrievalExpression} do BPMN: a mensagem e a
 * expressão sobre a carga dela ({@code mensagem.<campo>}).
 *
 * <p>
 * NOTE: {@code id} pode faltar, porque nenhum outro elemento a refere.
 * {@code language} é a linguagem da expressão, que o BPMN deixa trocar em cada
 * uma; sem ela, vale {@link #CEL}, e o nome curto {@code cel} é o mesmo.
 */
public record RetrievalExpression(String id, String messageRef,
    String messagePath, String language, List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  /** O URI da CEL no dialeto da plataforma (ADR 0019). */
  public static final String CEL = "urn:process-platform:expression:cel";

  private static final String CEL_SHORT_NAME = "cel";

  public RetrievalExpression {
    Objects.requireNonNull(messageRef, "messageRef");
    Objects.requireNonNull(messagePath, "messagePath");
    language = CEL_SHORT_NAME.equals(language) ? CEL : language;
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** A expressão em CEL, sem id nem extras. */
  public static RetrievalExpression of(String messageRef, String messagePath) {
    return new RetrievalExpression(null, messageRef, messagePath, null,
        List.of(), Map.of());
  }

  /** A expressão está na linguagem que a plataforma calcula. */
  public boolean isCel() {
    return language == null || CEL.equals(language);
  }
}
