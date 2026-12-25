package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.CorrelationPropertyBinding;
import dev.processplatform.process.graph.domain.model.CorrelationSubscription;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;

/**
 * Lê as propriedades, as chaves e as assinaturas de correlação declaradas no
 * processo, com a mesma leitura estrita do {@link DeclarationReader}.
 */
final class CorrelationDeclarationReader {

  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String TYPE = "type";
  private static final String EXPRESSIONS = "retrievalExpressions";
  private static final String MESSAGE_REF = "messageRef";
  private static final String MESSAGE_PATH = "messagePath";
  private static final String LANGUAGE = "language";
  private static final String PROPERTY_REFS = "correlationPropertyRefs";
  private static final String KEY_REF = "correlationKeyRef";
  private static final String BINDINGS = "bindings";
  private static final String PROPERTY_REF = "correlationPropertyRef";
  private static final String DATA_PATH = "dataPath";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final Set<String> PROPERTY_MEMBERS = Set.of(ID, NAME, TYPE,
      EXPRESSIONS, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> EXPRESSION_MEMBERS = Set.of(ID, MESSAGE_REF,
      MESSAGE_PATH, LANGUAGE, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> KEY_MEMBERS = Set.of(ID, NAME,
      PROPERTY_REFS, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> SUBSCRIPTION_MEMBERS = Set.of(ID, KEY_REF,
      BINDINGS, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> BINDING_MEMBERS = Set.of(ID, PROPERTY_REF,
      DATA_PATH, LANGUAGE, DOCUMENTATION, EXTENSIONS);

  private CorrelationDeclarationReader() {
  }

  /** As propriedades, ou nenhuma quando o documento não traz o membro. */
  static List<CorrelationProperty> properties(JsonNode json,
      DocumentPath path) {
    List<CorrelationProperty> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(property(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static CorrelationProperty property(JsonNode json,
      DocumentPath path) {
    JsonNode property = DeclarationReader.closed(json, path,
        PROPERTY_MEMBERS);
    return new CorrelationProperty(path.member(ID).text(property.get(ID)),
        path.member(NAME).optionalText(property.get(NAME)),
        path.member(TYPE).optionalText(property.get(TYPE)),
        expressions(property.get(EXPRESSIONS), path.member(EXPRESSIONS)),
        DeclarationReader.documentation(property.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(property.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  private static List<RetrievalExpression> expressions(JsonNode json,
      DocumentPath path) {
    List<RetrievalExpression> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(expression(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static RetrievalExpression expression(JsonNode json,
      DocumentPath path) {
    JsonNode expression = DeclarationReader.closed(json, path,
        EXPRESSION_MEMBERS);
    return new RetrievalExpression(
        path.member(ID).optionalText(expression.get(ID)),
        path.member(MESSAGE_REF).text(expression.get(MESSAGE_REF)),
        path.member(MESSAGE_PATH).text(expression.get(MESSAGE_PATH)),
        path.member(LANGUAGE).optionalText(expression.get(LANGUAGE)),
        DeclarationReader.documentation(expression.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(expression.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  /** As chaves, ou nenhuma quando o documento não traz o membro. */
  static List<CorrelationKey> keys(JsonNode json, DocumentPath path) {
    List<CorrelationKey> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(key(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static CorrelationKey key(JsonNode json, DocumentPath path) {
    JsonNode key = DeclarationReader.closed(json, path, KEY_MEMBERS);
    return new CorrelationKey(path.member(ID).text(key.get(ID)),
        path.member(NAME).optionalText(key.get(NAME)),
        DeclarationReader.texts(key.get(PROPERTY_REFS),
            path.member(PROPERTY_REFS)),
        DeclarationReader.documentation(key.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(key.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  /** As assinaturas, ou nenhuma quando o documento não traz o membro. */
  static List<CorrelationSubscription> subscriptions(JsonNode json,
      DocumentPath path) {
    List<CorrelationSubscription> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(subscription(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static CorrelationSubscription subscription(JsonNode json,
      DocumentPath path) {
    JsonNode subscription = DeclarationReader.closed(json, path,
        SUBSCRIPTION_MEMBERS);
    return new CorrelationSubscription(
        path.member(ID).text(subscription.get(ID)),
        path.member(KEY_REF).text(subscription.get(KEY_REF)),
        bindings(subscription.get(BINDINGS), path.member(BINDINGS)),
        DeclarationReader.documentation(subscription.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(subscription.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  private static List<CorrelationPropertyBinding> bindings(JsonNode json,
      DocumentPath path) {
    List<CorrelationPropertyBinding> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(binding(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static CorrelationPropertyBinding binding(JsonNode json,
      DocumentPath path) {
    JsonNode binding = DeclarationReader.closed(json, path, BINDING_MEMBERS);
    return new CorrelationPropertyBinding(
        path.member(ID).optionalText(binding.get(ID)),
        path.member(PROPERTY_REF).text(binding.get(PROPERTY_REF)),
        path.member(DATA_PATH).text(binding.get(DATA_PATH)),
        path.member(LANGUAGE).optionalText(binding.get(LANGUAGE)),
        DeclarationReader.documentation(binding.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(binding.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }
}
