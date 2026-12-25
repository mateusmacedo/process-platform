package dev.processplatform.run.adapters.in.rest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * Os valores que uma pessoa manda à execução, na resolução de um incidente ou
 * numa mensagem, pelo nome do campo: só a forma de cada um é conferida aqui; o
 * que depende da etapa ou da estrutura declarada é do interpretador, no worker.
 */
final class FieldValues {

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
    if (items.size() > TaskForm.MAX_LIST_ITEMS) {
      throw RunError.invalidInput("A lista do campo " + field + " aceita até "
          + TaskForm.MAX_LIST_ITEMS + " itens.");
    }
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
          + " aceita até " + StepField.MAX_ROWS + " linhas.");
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
      Object value = cell.getValue().isBoolean()
          ? cell.getValue().booleanValue()
          : itemOf(cell.getValue());
      if (value == null) {
        throw RunError.invalidInput("Cada valor das linhas do campo " + field
            + " precisa ser texto, número ou booleano.");
      }
      read.put(cell.getKey(), value);
    }
    return read;
  }

  /** O texto ou o número, ou {@code null} para outro tipo de valor. */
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
