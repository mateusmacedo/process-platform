package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Tira um esquema de um exemplo: só os nomes e os tipos dos campos, e nenhum
 * valor. Numa lista, os itens contam como exemplos da mesma coisa.
 */
final class JsonExampleSchema {

  private final boolean marksRequired;

  private JsonExampleSchema(boolean marksRequired) {
    this.marksRequired = marksRequired;
  }

  /** É obrigatório o campo que aparece em todos os exemplos. */
  static ObjectNode of(JsonNode example) {
    return new JsonExampleSchema(true).describe(List.of(example));
  }

  /**
   * WHY: o exemplo de uma chamada mostra o que foi enviado uma vez, e não o que
   * o serviço exige; nada fica obrigatório.
   */
  static ObjectNode optional(JsonNode example) {
    return new JsonExampleSchema(false).describe(List.of(example));
  }

  private ObjectNode describe(List<JsonNode> examples) {
    ObjectNode schema = JsonNodeFactory.instance.objectNode();
    ArrayNode types = schema.putArray("type");
    examples.stream().map(JsonExampleSchema::typeOf).distinct()
        .forEach(types::add);
    List<JsonNode> objects = examples.stream().filter(JsonNode::isObject)
        .toList();
    if (!objects.isEmpty()) {
      putFields(objects, schema);
    }
    List<JsonNode> items = examples.stream().filter(JsonNode::isArray)
        .flatMap(list -> StreamSupport.stream(list.spliterator(), false))
        .toList();
    if (!items.isEmpty()) {
      schema.set("items", describe(items));
    }
    return schema;
  }

  private void putFields(List<JsonNode> objects, ObjectNode schema) {
    Map<String, List<JsonNode>> values = new LinkedHashMap<>();
    for (JsonNode object : objects) {
      object.properties().forEach(field -> values
          .computeIfAbsent(field.getKey(), name -> new ArrayList<>())
          .add(field.getValue()));
    }
    ObjectNode properties = schema.putObject(SchemaParts.PROPERTIES);
    values.forEach((name, found) -> properties.set(name, describe(found)));
    if (marksRequired) {
      ArrayNode required = schema.putArray(SchemaParts.REQUIRED);
      values.entrySet().stream()
          .filter(entry -> entry.getValue().size() == objects.size())
          .map(Map.Entry::getKey).forEach(required::add);
    }
  }

  private static String typeOf(JsonNode value) {
    return switch (value.getNodeType()) {
      case OBJECT -> "object";
      case ARRAY -> "array";
      case BOOLEAN -> "boolean";
      case NUMBER -> "number";
      case NULL -> "null";
      default -> "string";
    };
  }
}
