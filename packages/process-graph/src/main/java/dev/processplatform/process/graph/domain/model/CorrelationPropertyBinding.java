package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Como tirar o valor de uma propriedade de correlação dos dados do processo, o
 * {@code CorrelationPropertyBinding} do BPMN: a propriedade e a expressão sobre
 * os dados das etapas ({@code etapas.<bloco>.<dado>}).
 *
 * <p>
 * NOTE: {@code id} pode faltar, porque nenhum outro elemento o refere.
 * {@code language} é a da expressão, como em {@link RetrievalExpression}.
 */
public record CorrelationPropertyBinding(String id,
    String correlationPropertyRef, String dataPath, String language,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public CorrelationPropertyBinding {
    Objects.requireNonNull(correlationPropertyRef, "correlationPropertyRef");
    Objects.requireNonNull(dataPath, "dataPath");
    language = ExpressionLanguage.normalized(language);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** O vínculo em CEL, sem id nem extras. */
  public static CorrelationPropertyBinding of(String correlationPropertyRef,
      String dataPath) {
    return new CorrelationPropertyBinding(null, correlationPropertyRef,
        dataPath, null, List.of(), Map.of());
  }

  /** A expressão está na linguagem que a plataforma calcula. */
  public boolean isCel() {
    return ExpressionLanguage.isCel(language);
  }
}
