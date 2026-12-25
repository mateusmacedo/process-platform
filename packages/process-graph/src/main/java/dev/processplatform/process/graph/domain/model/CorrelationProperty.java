package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Um campo da chave de correlação, a {@code CorrelationProperty} do BPMN: o
 * tipo do valor e uma expressão de extração para cada mensagem que o leva.
 *
 * <p>
 * NOTE: {@code name} e {@code type} podem faltar ([0..1]). O tipo é
 * {@code text}, {@code number}, {@code date}, {@code boolean} ou o id de uma
 * estrutura declarada; sem ele, qualquer valor simples serve.
 */
public record CorrelationProperty(String id, String name, String type,
    List<RetrievalExpression> retrievalExpressions,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public CorrelationProperty {
    Objects.requireNonNull(id, "id");
    retrievalExpressions = List.copyOf(retrievalExpressions);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** O nome para exibir e registrar: o escrito ou, sem ele, o id. */
  public String displayName() {
    String written = RunStep.filled(name);
    return written == null ? id : written;
  }

  /** A expressão que tira o valor da mensagem, vazia sem uma para ela. */
  public Optional<RetrievalExpression> expressionFor(String messageId) {
    for (RetrievalExpression expression : retrievalExpressions) {
      if (expression.messageRef().equals(messageId)) {
        return Optional.of(expression);
      }
    }
    return Optional.empty();
  }
}
