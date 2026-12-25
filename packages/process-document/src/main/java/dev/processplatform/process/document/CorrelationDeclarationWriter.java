package dev.processplatform.process.document;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.CorrelationPropertyBinding;
import dev.processplatform.process.graph.domain.model.CorrelationSubscription;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;

/**
 * Escreve as propriedades, as chaves e as assinaturas de correlação no formato
 * que o {@link CorrelationDeclarationReader} lê.
 *
 * <p>
 * NOTE: escreve do zero, sem partir do que o documento já trazia: a leitura
 * estrita não deixa membro nenhum fora do modelo.
 */
final class CorrelationDeclarationWriter {

  private static final String PROPERTIES = "correlationProperties";
  private static final String KEYS = "correlationKeys";
  private static final String SUBSCRIPTIONS = "correlationSubscriptions";
  private static final String LANGUAGE = "language";

  private CorrelationDeclarationWriter() {
  }

  /**
   * WHY: sem propriedades, sem chaves ou sem assinaturas, o membro delas não é
   * criado, para o documento que não o trazia voltar igual.
   */
  static void write(ObjectNode written, Declarations declarations) {
    List<CorrelationProperty> properties = declarations
        .correlationProperties();
    if (!properties.isEmpty() || written.has(PROPERTIES)) {
      ArrayNode items = written.putArray(PROPERTIES);
      properties.forEach(property -> items.add(property(property)));
    }
    List<CorrelationKey> keys = declarations.correlationKeys();
    if (!keys.isEmpty() || written.has(KEYS)) {
      ArrayNode items = written.putArray(KEYS);
      keys.forEach(key -> items.add(key(key)));
    }
    List<CorrelationSubscription> subscriptions = declarations
        .correlationSubscriptions();
    if (!subscriptions.isEmpty() || written.has(SUBSCRIPTIONS)) {
      ArrayNode items = written.putArray(SUBSCRIPTIONS);
      subscriptions
          .forEach(subscription -> items.add(subscription(subscription)));
    }
  }

  private static ObjectNode property(CorrelationProperty property) {
    ObjectNode written = identified(property);
    DocumentWriter.putOrRemove(written, "name", property.name());
    DocumentWriter.putOrRemove(written, "type", property.type());
    ArrayNode expressions = written.putArray("retrievalExpressions");
    for (RetrievalExpression expression : property.retrievalExpressions()) {
      expressions.add(expression(expression));
    }
    DeclarationWriter.baseElement(written, property);
    return written;
  }

  private static ObjectNode expression(RetrievalExpression expression) {
    ObjectNode written = identified(expression);
    written.put("messageRef", expression.messageRef());
    written.put("messagePath", expression.messagePath());
    DocumentWriter.putOrRemove(written, LANGUAGE, expression.language());
    DeclarationWriter.baseElement(written, expression);
    return written;
  }

  private static ObjectNode key(CorrelationKey key) {
    ObjectNode written = identified(key);
    DocumentWriter.putOrRemove(written, "name", key.name());
    written.set("correlationPropertyRefs",
        DeclarationWriter.texts(key.correlationPropertyRefs()));
    DeclarationWriter.baseElement(written, key);
    return written;
  }

  private static ObjectNode subscription(
      CorrelationSubscription subscription) {
    ObjectNode written = identified(subscription);
    written.put("correlationKeyRef", subscription.correlationKeyRef());
    ArrayNode bindings = written.putArray("bindings");
    for (CorrelationPropertyBinding binding : subscription.bindings()) {
      bindings.add(binding(binding));
    }
    DeclarationWriter.baseElement(written, subscription);
    return written;
  }

  private static ObjectNode binding(CorrelationPropertyBinding binding) {
    ObjectNode written = identified(binding);
    written.put("correlationPropertyRef", binding.correlationPropertyRef());
    written.put("dataPath", binding.dataPath());
    DocumentWriter.putOrRemove(written, LANGUAGE, binding.language());
    DeclarationWriter.baseElement(written, binding);
    return written;
  }

  private static ObjectNode identified(BaseElement element) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    DocumentWriter.putOrRemove(written, "id", element.id());
    return written;
  }
}
