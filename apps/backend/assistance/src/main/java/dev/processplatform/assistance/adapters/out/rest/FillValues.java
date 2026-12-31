package dev.processplatform.assistance.adapters.out.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * O valor de um dado como a pessoa o leria. Objeto, como a referência de
 * arquivo, não tem leitura.
 */
final class FillValues {

  private FillValues() {
  }

  static Optional<String> textOf(JsonNode value) {
    if (value == null || value.isNull() || value.isObject()) {
      return Optional.empty();
    }
    return value.isArray() ? joined(value) : Optional.of(scalarOf(value));
  }

  private static Optional<String> joined(JsonNode list) {
    List<String> items = new ArrayList<>();
    list.forEach(item -> {
      if (item.isValueNode() && !item.isNull()) {
        items.add(scalarOf(item));
      }
    });
    return items.isEmpty()
        ? Optional.empty()
        : Optional.of(String.join(", ", items));
  }

  private static String scalarOf(JsonNode value) {
    if (value.isBoolean()) {
      return value.booleanValue() ? "sim" : "não";
    }
    return value.isNumber()
        ? value.decimalValue().toPlainString()
        : value.asText();
  }
}
