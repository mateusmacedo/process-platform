package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;

/**
 * Lê as definições do processo ({@code declarations}) e as definições de
 * evento, contidas ou declaradas.
 *
 * <p>
 * NOTE: ao contrário do resto do documento, aqui a leitura é estrita: membro
 * desconhecido, tipo de definição que o motor não executa e palavra-chave fora
 * do recorte do ADR 0035 recusam com {@code invalid_input}.
 */
final class DeclarationReader {

  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String TYPE = "type";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final String PROPERTIES = "properties";
  private static final String REQUIRED = "required";
  private static final String FORMAT = "format";
  private static final String ENUM = "enum";
  private static final String STRING = "string";
  private static final String DATE = "date";
  private static final String TYPE_LANGUAGE_MEMBER = "typeLanguage";
  private static final String ITEM_DEFINITIONS = "itemDefinitions";
  private static final String ERRORS = "errors";
  private static final String EVENT_DEFINITIONS = "eventDefinitions";
  private static final String ESCALATIONS = "escalations";
  private static final String SIGNALS = "signals";
  private static final String MESSAGES = "messages";
  private static final String PROPERTIES_OF_KEYS = "correlationProperties";
  private static final String KEYS = "correlationKeys";
  private static final String SUBSCRIPTIONS = "correlationSubscriptions";
  private static final String INTERFACES = "interfaces";
  private static final String SUPPORTED = "supportedInterfaceRefs";
  private static final String COLLECTION = "collection";
  private static final String STRUCTURE = "structure";
  private static final String STRUCTURE_REF = "structureRef";
  private static final String ERROR_CODE = "errorCode";
  private static final String ERROR_REF = "errorRef";
  private static final String ESCALATION_CODE = "escalationCode";
  private static final String ESCALATION_REF = "escalationRef";
  private static final String SIGNAL_REF = "signalRef";
  private static final String SCHEMA = "$schema";
  private static final String ADDITIONAL_PROPERTIES = "additionalProperties";
  private static final String TITLE = "title";
  private static final String TEXT_FORMAT = "textFormat";
  private static final Set<String> MEMBERS = Set.of(TYPE_LANGUAGE_MEMBER,
      ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS,
      MESSAGES, PROPERTIES_OF_KEYS, KEYS, SUBSCRIPTIONS, INTERFACES,
      SUPPORTED, CollaborationReader.COLLABORATION);
  private static final Set<String> ITEM_MEMBERS = Set.of(ID, "kind",
      COLLECTION, STRUCTURE, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> ERROR_MEMBERS = Set.of(ID, NAME, ERROR_CODE,
      STRUCTURE_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> ERROR_DEFINITION_MEMBERS = Set.of(ID, TYPE,
      ERROR_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> ESCALATION_MEMBERS = Set.of(ID, NAME,
      ESCALATION_CODE, STRUCTURE_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> ESCALATION_DEFINITION_MEMBERS = Set.of(ID,
      TYPE, ESCALATION_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> SIGNAL_MEMBERS = Set.of(ID, NAME,
      STRUCTURE_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> SIGNAL_DEFINITION_MEMBERS = Set.of(ID, TYPE,
      SIGNAL_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> SCHEMA_MEMBERS = Set.of(SCHEMA, TYPE,
      PROPERTIES, REQUIRED, ADDITIONAL_PROPERTIES);
  private static final Set<String> PROPERTY_MEMBERS = Set.of(TYPE, TITLE,
      FORMAT, ENUM, "default");

  private DeclarationReader() {
  }

  /** As definições, ou nenhuma quando o documento não traz o membro. */
  static Declarations read(JsonNode json, DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return Declarations.empty();
    }
    JsonNode declarations = closed(json, path, MEMBERS);
    requireTypeLanguage(declarations.get(TYPE_LANGUAGE_MEMBER),
        path.member(TYPE_LANGUAGE_MEMBER));
    return new Declarations(
        items(declarations.get(ITEM_DEFINITIONS),
            path.member(ITEM_DEFINITIONS)),
        errors(declarations.get(ERRORS), path.member(ERRORS)),
        eventDefinitions(declarations.get(EVENT_DEFINITIONS),
            path.member(EVENT_DEFINITIONS)),
        escalations(declarations.get(ESCALATIONS),
            path.member(ESCALATIONS)),
        signals(declarations.get(SIGNALS), path.member(SIGNALS)),
        MessageDeclarationReader.messages(declarations.get(MESSAGES),
            path.member(MESSAGES)),
        CorrelationDeclarationReader.properties(
            declarations.get(PROPERTIES_OF_KEYS),
            path.member(PROPERTIES_OF_KEYS)),
        CorrelationDeclarationReader.keys(declarations.get(KEYS),
            path.member(KEYS)),
        CorrelationDeclarationReader.subscriptions(
            declarations.get(SUBSCRIPTIONS), path.member(SUBSCRIPTIONS)),
        InterfaceDeclarationReader.interfaces(declarations.get(INTERFACES),
            path.member(INTERFACES)),
        texts(declarations.get(SUPPORTED), path.member(SUPPORTED)),
        CollaborationReader.read(declarations, path));
  }

  /** A lista de definições de evento; ausente vale vazia. */
  static List<EventDefinition> eventDefinitions(JsonNode json,
      DocumentPath path) {
    List<EventDefinition> definitions = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return definitions;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      definitions.add(eventDefinition(items.get(index), path.item(index)));
    }
    return definitions;
  }

  private static EventDefinition eventDefinition(JsonNode json,
      DocumentPath path) {
    JsonNode written = path.object(json);
    DocumentPath typePath = path.member(TYPE);
    EventDefinition.Type type = EventDefinition.Type
        .fromValue(typePath.text(written.get(TYPE)))
        .orElseThrow(typePath::refusal);
    return switch (type) {
      case ERROR -> errorDefinition(written, path);
      case ESCALATION -> escalationDefinition(written, path);
      case SIGNAL -> signalDefinition(written, path);
      case MESSAGE -> MessageDeclarationReader.definition(written, path);
      case TIMER -> TimerDefinitionJson.read(written, path);
    };
  }

  private static EventDefinition errorDefinition(JsonNode json,
      DocumentPath path) {
    JsonNode definition = closed(json, path, ERROR_DEFINITION_MEMBERS);
    return new EventDefinition.ErrorDefinition(
        path.member(ID).text(definition.get(ID)),
        path.member(ERROR_REF).optionalText(definition.get(ERROR_REF)),
        documentation(definition.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        extensions(definition.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  private static EventDefinition escalationDefinition(JsonNode json,
      DocumentPath path) {
    JsonNode definition = closed(json, path, ESCALATION_DEFINITION_MEMBERS);
    return new EventDefinition.EscalationDefinition(
        path.member(ID).text(definition.get(ID)),
        path.member(ESCALATION_REF)
            .optionalText(definition.get(ESCALATION_REF)),
        documentation(definition.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        extensions(definition.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  private static EventDefinition signalDefinition(JsonNode json,
      DocumentPath path) {
    JsonNode definition = closed(json, path, SIGNAL_DEFINITION_MEMBERS);
    return new EventDefinition.SignalDefinition(
        path.member(ID).text(definition.get(ID)),
        path.member(SIGNAL_REF).optionalText(definition.get(SIGNAL_REF)),
        documentation(definition.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        extensions(definition.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  private static void requireTypeLanguage(JsonNode json, DocumentPath path) {
    if (!DocumentPath.isAbsent(json)
        && !Declarations.TYPE_LANGUAGE.equals(path.text(json))) {
      throw path.refusal();
    }
  }

  private static List<ItemDeclaration> items(JsonNode json,
      DocumentPath path) {
    List<ItemDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(item(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static ItemDeclaration item(JsonNode json, DocumentPath path) {
    JsonNode item = closed(json, path, ITEM_MEMBERS);
    JsonNode collection = item.get(COLLECTION);
    boolean many = !DocumentPath.isAbsent(collection)
        && path.member(COLLECTION).bool(collection);
    return new ItemDeclaration(path.member(ID).text(item.get(ID)),
        kind(item.get("kind"), path.member("kind")), many,
        structure(item.get(STRUCTURE), path.member(STRUCTURE)),
        documentation(item.get(DOCUMENTATION), path.member(DOCUMENTATION)),
        extensions(item.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  private static ItemDeclaration.Kind kind(JsonNode json, DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return ItemDeclaration.Kind.INFORMATION;
    }
    return ItemDeclaration.Kind.fromValue(path.text(json))
        .orElseThrow(path::refusal);
  }

  private static ItemDeclaration.Structure structure(JsonNode json,
      DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return null;
    }
    JsonNode schema = closed(json, path, SCHEMA_MEMBERS);
    requireObjectSchema(schema, path);
    List<String> required = texts(schema.get(REQUIRED), path.member(REQUIRED));
    JsonNode properties = schema.get(PROPERTIES);
    Map<String, ActivityField> fields = new LinkedHashMap<>();
    if (!DocumentPath.isAbsent(properties)) {
      DocumentPath at = path.member(PROPERTIES);
      for (Map.Entry<String, JsonNode> entry : at.object(properties)
          .properties()) {
        String name = entry.getKey();
        fields.put(name, property(name, entry.getValue(), at.member(name),
            required.contains(name)));
      }
    }
    if (!fields.keySet().containsAll(required)) {
      throw path.member(REQUIRED).refusal();
    }
    return new ItemDeclaration.Structure(List.copyOf(fields.values()));
  }

  private static void requireObjectSchema(JsonNode schema, DocumentPath path) {
    if (!"object".equals(path.member(TYPE).text(schema.get(TYPE)))) {
      throw path.member(TYPE).refusal();
    }
    requireTypeLanguage(schema.get(SCHEMA), path.member(SCHEMA));
    JsonNode additional = schema.get(ADDITIONAL_PROPERTIES);
    boolean open = !DocumentPath.isAbsent(additional)
        && path.member(ADDITIONAL_PROPERTIES).bool(additional);
    if (open) {
      throw path.member(ADDITIONAL_PROPERTIES).refusal();
    }
  }

  private static ActivityField property(String name, JsonNode json,
      DocumentPath path, boolean required) {
    JsonNode property = closed(json, path, PROPERTY_MEMBERS);
    String type = path.member(TYPE).text(property.get(TYPE));
    String format = path.member(FORMAT).optionalText(property.get(FORMAT));
    List<String> options = texts(property.get(ENUM), path.member(ENUM));
    boolean listed = !DocumentPath.isAbsent(property.get(ENUM));
    if (name.isBlank() || listed && options.isEmpty()) {
      throw path.refusal();
    }
    String title = path.member(TITLE)
        .optionalText(property.get(TITLE));
    return new ActivityField(name, title == null ? "" : title,
        propertyType(type, format, listed, path), required, options);
  }

  private static ActivityField.Type propertyType(String type, String format,
      boolean listed, DocumentPath path) {
    boolean plain = format == null && !listed;
    if (STRING.equals(type)) {
      if (plain) {
        return ActivityField.Type.TEXT;
      }
      if (listed && format == null) {
        return ActivityField.Type.CHOICE;
      }
      if (DATE.equals(format) && !listed) {
        return ActivityField.Type.DATE;
      }
    }
    if (plain && "number".equals(type)) {
      return ActivityField.Type.NUMBER;
    }
    if (plain && "boolean".equals(type)) {
      return ActivityField.Type.BOOLEAN;
    }
    throw path.refusal();
  }

  private static List<ErrorDeclaration> errors(JsonNode json,
      DocumentPath path) {
    List<ErrorDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(error(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static ErrorDeclaration error(JsonNode json, DocumentPath path) {
    JsonNode error = closed(json, path, ERROR_MEMBERS);
    return new ErrorDeclaration(path.member(ID).text(error.get(ID)),
        path.member(NAME).text(error.get(NAME)),
        path.member(ERROR_CODE).optionalText(error.get(ERROR_CODE)),
        path.member(STRUCTURE_REF).optionalText(error.get(STRUCTURE_REF)),
        documentation(error.get(DOCUMENTATION), path.member(DOCUMENTATION)),
        extensions(error.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  private static List<SignalDeclaration> signals(JsonNode json,
      DocumentPath path) {
    List<SignalDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(signal(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static SignalDeclaration signal(JsonNode json, DocumentPath path) {
    JsonNode signal = closed(json, path, SIGNAL_MEMBERS);
    return new SignalDeclaration(path.member(ID).text(signal.get(ID)),
        path.member(NAME).text(signal.get(NAME)),
        path.member(STRUCTURE_REF).optionalText(signal.get(STRUCTURE_REF)),
        documentation(signal.get(DOCUMENTATION), path.member(DOCUMENTATION)),
        extensions(signal.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  private static List<EscalationDeclaration> escalations(JsonNode json,
      DocumentPath path) {
    List<EscalationDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(escalation(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static EscalationDeclaration escalation(JsonNode json,
      DocumentPath path) {
    JsonNode escalation = closed(json, path, ESCALATION_MEMBERS);
    return new EscalationDeclaration(
        path.member(ID).text(escalation.get(ID)),
        path.member(NAME).text(escalation.get(NAME)),
        path.member(ESCALATION_CODE)
            .optionalText(escalation.get(ESCALATION_CODE)),
        path.member(STRUCTURE_REF)
            .optionalText(escalation.get(STRUCTURE_REF)),
        documentation(escalation.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        extensions(escalation.get(EXTENSIONS), path.member(EXTENSIONS)));
  }

  static List<Documentation> documentation(JsonNode json,
      DocumentPath path) {
    List<Documentation> documented = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return documented;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode entry = closed(items.get(index), at,
          Set.of("text", TEXT_FORMAT));
      documented.add(new Documentation(
          at.member("text").text(entry.get("text")),
          at.member(TEXT_FORMAT).optionalText(entry.get(TEXT_FORMAT))));
    }
    return documented;
  }

  static Map<String, Object> extensions(JsonNode json,
      DocumentPath path) {
    Map<String, Object> extensions = new LinkedHashMap<>();
    if (DocumentPath.isAbsent(json)) {
      return extensions;
    }
    for (Map.Entry<String, JsonNode> entry : path.object(json).properties()) {
      extensions.put(entry.getKey(), plainValue(entry.getValue()));
    }
    return extensions;
  }

  private static Object plainValue(JsonNode json) {
    if (json.isObject()) {
      Map<String, Object> members = new LinkedHashMap<>();
      for (Map.Entry<String, JsonNode> entry : json.properties()) {
        members.put(entry.getKey(), plainValue(entry.getValue()));
      }
      return members;
    }
    if (json.isArray()) {
      List<Object> items = new ArrayList<>();
      for (JsonNode item : json) {
        items.add(plainValue(item));
      }
      return items;
    }
    if (json.isTextual()) {
      return json.textValue();
    }
    if (json.isBoolean()) {
      return json.booleanValue();
    }
    return json.isNumber() ? json.numberValue() : null;
  }

  /** A lista de textos; ausente vale vazia. */
  static List<String> texts(JsonNode json, DocumentPath path) {
    List<String> texts = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return texts;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      texts.add(path.item(index).text(items.get(index)));
    }
    return texts;
  }

  /** O objeto sem nenhum membro além dos esperados. */
  static JsonNode closed(JsonNode json, DocumentPath path,
      Set<String> members) {
    JsonNode object = path.object(json);
    for (Map.Entry<String, JsonNode> entry : object.properties()) {
      if (!members.contains(entry.getKey())) {
        throw path.member(entry.getKey()).refusal();
      }
    }
    return object;
  }
}
