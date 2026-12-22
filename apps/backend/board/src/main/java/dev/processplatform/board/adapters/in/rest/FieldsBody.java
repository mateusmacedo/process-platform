package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFieldChanges;
import dev.processplatform.board.core.domain.model.CardFields;

/**
 * O esquema dos campos e os valores dos campos como chegam no JSON do pedido,
 * nos tipos que o núcleo recebe: texto, número em {@code BigDecimal}, sim ou
 * não, lista, objeto (na ordem do JSON) e {@code null}.
 */
final class FieldsBody {

  private static final String FIELDS_PROPERTY = "fields";

  private FieldsBody() {
  }

  /** O recorte de JSON Schema dos campos; sem esquema, o tipo não tem campos. */
  static CardFields schemaOf(JsonNode schema) {
    if (schema == null || schema.isNull()) {
      return CardFields.none();
    }
    return CardFields.fromSchema(objectOf(schema, FIELDS_PROPERTY));
  }

  /** Os valores do pedido; o campo com {@code null} fica sem valor. */
  static Map<String, Object> valuesOf(JsonNode fields) {
    Map<String, Object> values = new HashMap<>();
    if (fields == null || fields.isNull()) {
      return values;
    }
    for (Map.Entry<String, Object> entry : objectOf(fields, FIELDS_PROPERTY)
        .entrySet()) {
      if (entry.getValue() != null) {
        values.put(entry.getKey(), entry.getValue());
      }
    }
    return values;
  }

  /** A mudança nos valores: o campo com {@code null} perde o valor. */
  static CardFieldChanges changesOf(JsonNode fields) {
    Set<String> cleared = new HashSet<>();
    for (Map.Entry<String, Object> entry : objectOf(fields, FIELDS_PROPERTY)
        .entrySet()) {
      if (entry.getValue() == null) {
        cleared.add(entry.getKey());
      }
    }
    return new CardFieldChanges(valuesOf(fields), cleared);
  }

  private static Map<String, Object> objectOf(JsonNode node, String name) {
    if (!node.isObject()) {
      throw BoardError.invalidInput(name + " precisa ser um objeto JSON");
    }
    Map<String, Object> object = new LinkedHashMap<>();
    node.properties()
        .forEach(
            entry -> object.put(entry.getKey(), valueOf(entry.getValue())));
    return object;
  }

  private static Object valueOf(JsonNode node) {
    if (node.isNull()) {
      return null;
    }
    if (node.isTextual()) {
      return node.textValue();
    }
    if (node.isNumber()) {
      return node.decimalValue();
    }
    if (node.isBoolean()) {
      return node.booleanValue();
    }
    if (node.isArray()) {
      List<Object> items = new ArrayList<>();
      node.forEach(item -> items.add(valueOf(item)));
      return items;
    }
    return objectOf(node, FIELDS_PROPERTY);
  }
}
