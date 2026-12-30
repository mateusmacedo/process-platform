package dev.processplatform.run.adapters.in.rest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.StructureLimits;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * Os valores que uma pessoa manda à execução, na resolução de um incidente ou
 * numa mensagem, pelo nome do campo: só a forma de cada um é conferida aqui; o
 * que depende da etapa ou da estrutura declarada é do interpretador, no worker.
 */
final class FieldValues {

  private static final String ACCEPTS_UP_TO = " aceita até ";

  private FieldValues() {
  }

  /** Os valores nas formas que o interpretador lê; sem objeto, vazio. */
  static Map<String, Object> of(Map<String, FieldValue> values) {
    Map<String, Object> read = new LinkedHashMap<>();
    if (values == null) {
      return read;
    }
    for (Map.Entry<String, FieldValue> entry : values.entrySet()) {
      FieldValue written = entry.getValue();
      JsonNode value = written == null ? null : written.json();
      read.put(entry.getKey(), valueOf(entry.getKey(), value));
    }
    return read;
  }

  /**
   * Os valores da carga de uma mensagem, com objeto e lista em qualquer nível
   * que uma estrutura do processo declara ({@link StructureLimits}).
   */
  static Map<String, Object> payload(Map<String, FieldValue> values) {
    Map<String, Object> read = new LinkedHashMap<>();
    if (values == null) {
      return read;
    }
    values.forEach((name, written) -> read.put(name,
        structuredOf(name, written == null ? null : written.json(), 1)));
    return read;
  }

  /** {@code level} é o nível do campo na estrutura, a partir de 1. */
  private static Object structuredOf(String field, JsonNode value, int level) {
    if (value == null || value.isNull()) {
      return null;
    }
    if (value.isObject()) {
      return membersOf(field, value, level + 1);
    }
    if (!value.isArray()) {
      return valueOf(field, value);
    }
    requireListSize(field, value);
    List<Object> items = new ArrayList<>();
    for (JsonNode item : value) {
      items.add(structuredOf(field, item, level));
    }
    return items;
  }

  private static Map<String, Object> membersOf(String field, JsonNode object,
      int level) {
    if (level > StructureLimits.MAX_DEPTH) {
      throw RunError.invalidInput("O campo " + field + " passa de "
          + StructureLimits.MAX_DEPTH + " níveis de campos.");
    }
    if (object.size() > StructureLimits.MAX_FIELDS) {
      throw RunError.invalidInput("O objeto do campo " + field
          + ACCEPTS_UP_TO + StructureLimits.MAX_FIELDS + " campos.");
    }
    Map<String, Object> members = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> member : object.properties()) {
      String path = field + "." + member.getKey();
      members.put(member.getKey(),
          structuredOf(path, member.getValue(), level));
    }
    return members;
  }

  private static void requireListSize(String field, JsonNode items) {
    if (items.size() > TaskForm.MAX_LIST_ITEMS) {
      throw RunError.invalidInput("A lista do campo " + field + ACCEPTS_UP_TO
          + TaskForm.MAX_LIST_ITEMS + " itens.");
    }
  }

  private static Object valueOf(String field, JsonNode value) {
    if (value == null || value.isNull()) {
      return null;
    }
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    if (value.isArray()) {
      return value.path(0).isObject()
          ? rowsOf(field, value)
          : itemsOf(field, value);
    }
    Object item = itemOf(value);
    if (item == null) {
      throw RunError.invalidInput("O valor do campo " + field
          + " precisa ser texto, número, booleano, nulo ou lista.");
    }
    return item;
  }

  private static List<Object> itemsOf(String field, JsonNode items) {
    requireListSize(field, items);
    List<Object> read = new ArrayList<>();
    for (JsonNode item : items) {
      Object text = itemOf(item);
      if (text == null) {
        throw RunError.invalidInput("Cada item da lista do campo " + field
            + " precisa ser texto ou número.");
      }
      read.add(text);
    }
    return read;
  }

  private static List<Object> rowsOf(String field, JsonNode rows) {
    if (rows.size() > StepField.MAX_ROWS) {
      throw RunError.invalidInput("O grupo do campo " + field
          + ACCEPTS_UP_TO + StepField.MAX_ROWS + " linhas.");
    }
    List<Object> read = new ArrayList<>();
    for (JsonNode row : rows) {
      if (!row.isObject() || row.isEmpty()
          || row.size() > StepField.MAX_GROUP_FIELDS) {
        throw RunError.invalidInput("Cada linha do campo " + field
            + " precisa ser um objeto de 1 a " + StepField.MAX_GROUP_FIELDS
            + " valores.");
      }
      read.add(rowOf(field, row));
    }
    return read;
  }

  private static Map<String, Object> rowOf(String field, JsonNode row) {
    Map<String, Object> read = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> cell : row.properties()) {
      Object value = cellOf(field, cell.getValue());
      if (value == null) {
        throw RunError.invalidInput("Cada valor das linhas do campo " + field
            + " precisa ser texto, número, booleano ou lista.");
      }
      read.put(cell.getKey(), value);
    }
    return read;
  }

  /** O texto ou o número, ou {@code null} para outro tipo de valor. */
  private static Object cellOf(String field, JsonNode value) {
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    return value.isArray() ? itemsOf(field, value) : itemOf(value);
  }

  private static Object itemOf(JsonNode value) {
    if (value.isTextual()) {
      return value.textValue();
    }
    if (value.isNumber()) {
      return value.doubleValue();
    }
    return null;
  }
}
