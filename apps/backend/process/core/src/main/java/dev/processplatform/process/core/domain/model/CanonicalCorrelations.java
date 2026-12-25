package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.putText;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.string;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;

/** A forma canônica das propriedades e das chaves de correlação. */
final class CanonicalCorrelations {

  private CanonicalCorrelations() {
  }

  /**
   * WHY: sem propriedades ou sem chaves, o membro delas fica de fora, para o
   * resumo das versões já publicadas não mudar.
   */
  static void put(Map<String, String> members, Declarations declarations) {
    List<String> properties = new ArrayList<>();
    for (CorrelationProperty property : declarations
        .correlationProperties()) {
      properties.add(property(property));
    }
    List<String> keys = new ArrayList<>();
    for (CorrelationKey key : declarations.correlationKeys()) {
      keys.add(key(key));
    }
    if (!properties.isEmpty()) {
      members.put("correlationProperties", array(properties));
    }
    if (!keys.isEmpty()) {
      members.put("correlationKeys", array(keys));
    }
  }

  private static String property(CorrelationProperty property) {
    Map<String, String> members = CanonicalDeclarations.base(property);
    putText(members, "name", property.name());
    putText(members, "type", property.type());
    List<String> expressions = new ArrayList<>();
    for (RetrievalExpression expression : property.retrievalExpressions()) {
      expressions.add(expression(expression));
    }
    members.put("retrievalExpressions", array(expressions));
    return object(members);
  }

  private static String expression(RetrievalExpression expression) {
    Map<String, String> members = CanonicalDeclarations.base(expression);
    putText(members, "language", expression.language());
    members.put("messagePath", string(expression.messagePath()));
    members.put("messageRef", string(expression.messageRef()));
    return object(members);
  }

  private static String key(CorrelationKey key) {
    Map<String, String> members = CanonicalDeclarations.base(key);
    putText(members, "name", key.name());
    List<String> refs = new ArrayList<>();
    for (String ref : key.correlationPropertyRefs()) {
      refs.add(string(ref));
    }
    members.put("correlationPropertyRefs", array(refs));
    return object(members);
  }
}
