package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

/**
 * Lê a estrutura de um item de dados: o recorte de JSON Schema do ADR 0035,
 * com objeto dentro de objeto e lista de valores simples ou de objetos.
 *
 * <p>
 * NOTE: a leitura é estrita, como a das outras definições: a palavra-chave
 * fora do recorte recusa o documento, com o caminho dela.
 */
final class StructureReader {

  static final String TYPE = "type";
  static final String TITLE = "title";
  static final String PROPERTIES = "properties";
  static final String REQUIRED = "required";
  static final String ITEMS = "items";
  static final String FORMAT = "format";
  static final String ENUM = "enum";
  static final String DEFAULT = "default";
  static final String ADDITIONAL_PROPERTIES = "additionalProperties";
  static final String OBJECT = "object";
  static final String ARRAY = "array";
  static final String STRING = "string";
  static final String NUMBER = "number";
  static final String BOOLEAN = "boolean";
  static final String DATE = "date";
  static final String SCHEMA = "$schema";

  private static final Set<String> SCHEMA_MEMBERS = Set.of(SCHEMA, TYPE,
      PROPERTIES, REQUIRED, ADDITIONAL_PROPERTIES);
  private static final Set<String> PROPERTY_MEMBERS = Set.of(TYPE, TITLE,
      FORMAT, ENUM, DEFAULT);
  private static final Set<String> OBJECT_MEMBERS = Set.of(TYPE, TITLE,
      PROPERTIES, REQUIRED, ADDITIONAL_PROPERTIES);
  private static final Set<String> LIST_MEMBERS = Set.of(TYPE, TITLE, ITEMS);
  private static final Set<String> SIMPLE_ITEM_MEMBERS = Set.of(TYPE, FORMAT,
      ENUM);
  private static final Set<String> OBJECT_ITEM_MEMBERS = Set.of(TYPE,
      PROPERTIES, REQUIRED, ADDITIONAL_PROPERTIES);

  private StructureReader() {
  }

  /** A estrutura, ou {@code null} quando o item não a declara. */
  static ItemDeclaration.Structure read(JsonNode json, DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return null;
    }
    JsonNode schema = DeclarationReader.closed(json, path, SCHEMA_MEMBERS);
    if (!OBJECT.equals(typeOf(schema, path))) {
      throw path.member(TYPE).refusal();
    }
    DeclarationReader.requireTypeLanguage(schema.get(SCHEMA),
        path.member(SCHEMA));
    return new ItemDeclaration.Structure(fields(schema, path));
  }

  private static String typeOf(JsonNode schema, DocumentPath path) {
    return path.member(TYPE).text(schema.get(TYPE));
  }

  private static List<ItemField> fields(JsonNode schema, DocumentPath path) {
    requireNoAdditional(schema, path);
    List<String> required = DeclarationReader.texts(schema.get(REQUIRED),
        path.member(REQUIRED));
    JsonNode properties = schema.get(PROPERTIES);
    List<ItemField> fields = new ArrayList<>();
    if (!DocumentPath.isAbsent(properties)) {
      DocumentPath at = path.member(PROPERTIES);
      for (Map.Entry<String, JsonNode> entry : at.object(properties)
          .properties()) {
        String name = entry.getKey();
        fields.add(field(name, entry.getValue(), at.member(name),
            required.contains(name)));
      }
    }
    List<String> names = fields.stream().map(ItemField::name).toList();
    if (!names.containsAll(required)) {
      throw path.member(REQUIRED).refusal();
    }
    return fields;
  }

  private static void requireNoAdditional(JsonNode schema,
      DocumentPath path) {
    JsonNode additional = schema.get(ADDITIONAL_PROPERTIES);
    DocumentPath at = path.member(ADDITIONAL_PROPERTIES);
    if (!DocumentPath.isAbsent(additional) && at.bool(additional)) {
      throw at.refusal();
    }
  }

  private static ItemField field(String name, JsonNode json,
      DocumentPath path, boolean required) {
    if (name.isBlank()) {
      throw path.refusal();
    }
    return switch (typeOf(path.object(json), path)) {
      case OBJECT -> {
        JsonNode schema = DeclarationReader.closed(json, path,
            OBJECT_MEMBERS);
        yield new ObjectField(name, title(schema, path), required,
            fields(schema, path));
      }
      case ARRAY -> {
        JsonNode schema = DeclarationReader.closed(json, path, LIST_MEMBERS);
        yield new ListField(name, title(schema, path), required,
            listItem(schema.get(ITEMS), path.member(ITEMS)));
      }
      default -> {
        JsonNode schema = DeclarationReader.closed(json, path,
            PROPERTY_MEMBERS);
        ActivityField.Type type = simpleType(schema, path);
        yield new ActivityField(name, title(schema, path), type, required,
            options(schema, path));
      }
    };
  }

  private static String title(JsonNode schema, DocumentPath path) {
    String title = path.member(TITLE).optionalText(schema.get(TITLE));
    return title == null ? "" : title;
  }

  private static ListField.Item listItem(JsonNode json, DocumentPath path) {
    String type = typeOf(path.object(json), path);
    if (OBJECT.equals(type)) {
      return new ListField.ObjectItem(fields(
          DeclarationReader.closed(json, path, OBJECT_ITEM_MEMBERS), path));
    }
    JsonNode schema = DeclarationReader.closed(json, path,
        SIMPLE_ITEM_MEMBERS);
    return new ListField.SimpleItem(simpleType(schema, path),
        options(schema, path));
  }

  private static List<String> options(JsonNode schema, DocumentPath path) {
    return DeclarationReader.texts(schema.get(ENUM), path.member(ENUM));
  }

  private static ActivityField.Type simpleType(JsonNode schema,
      DocumentPath path) {
    String type = typeOf(schema, path);
    String format = path.member(FORMAT).optionalText(schema.get(FORMAT));
    boolean listed = !DocumentPath.isAbsent(schema.get(ENUM));
    if (listed) {
      boolean closedList = STRING.equals(type) && format == null
          && !options(schema, path).isEmpty();
      return accepted(closedList, ActivityField.Type.CHOICE, path);
    }
    if (format != null) {
      boolean date = STRING.equals(type) && DATE.equals(format);
      return accepted(date, ActivityField.Type.DATE, path);
    }
    return switch (type) {
      case STRING -> ActivityField.Type.TEXT;
      case NUMBER -> ActivityField.Type.NUMBER;
      case BOOLEAN -> ActivityField.Type.BOOLEAN;
      default -> throw path.refusal();
    };
  }

  private static ActivityField.Type accepted(boolean fits,
      ActivityField.Type type, DocumentPath path) {
    if (!fits) {
      throw path.refusal();
    }
    return type;
  }
}
