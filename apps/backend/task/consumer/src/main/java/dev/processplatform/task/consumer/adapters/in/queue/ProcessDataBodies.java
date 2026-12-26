package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.ProcessData.Field;
import dev.processplatform.task.core.domain.model.ProcessData.Step;
import dev.processplatform.task.core.domain.model.ProcessData.Subfield;

/**
 * O {@code processData} do {@code task.dispatched.v1} nos dados que a tarefa
 * mostra.
 *
 * <p>
 * WHY: ao contrário dos demais campos da mensagem, nada aqui a recusa. Os
 * dados são só para a pessoa ler, e um tipo novo ou um rótulo que falte não
 * pode deixar a etapa sem tarefa.
 */
final class ProcessDataBodies {

  private ProcessDataBodies() {
  }

  /** Os dados do corpo; sem o campo, a tarefa não tem dados a mostrar. */
  static ProcessData of(JsonNode body) {
    JsonNode data = body.path("processData");
    List<Step> steps = new ArrayList<>();
    for (JsonNode step : data.path("steps")) {
      steps.add(new Step(textOf(step, "step"), textOf(step, "name"),
          fieldsOf(step)));
    }
    return new ProcessData(fields(data.path("inputs")), steps,
        omittedFieldsOf(body));
  }

  /** Quantos campos a execução tirou dos dados porque passaram do teto. */
  static int omittedFieldsOf(JsonNode body) {
    return Math.max(0,
        body.path("processData").path("omittedFields").asInt(0));
  }

  private static List<Field> fieldsOf(JsonNode step) {
    return fields(step.path("fields"));
  }

  private static List<Field> fields(JsonNode listed) {
    List<Field> fields = new ArrayList<>();
    for (JsonNode field : listed) {
      fields.add(new Field(textOf(field, "id"), textOf(field, "label"),
          textOf(field, "type"), itemTypeOf(field), subfieldsOf(field),
          valueOf(field.path("value"))));
    }
    return fields;
  }

  private static Optional<String> itemTypeOf(JsonNode field) {
    if (!field.hasNonNull("itemType")) {
      return Optional.empty();
    }
    return Optional.of(textOf(field, "itemType"));
  }

  private static List<Subfield> subfieldsOf(JsonNode field) {
    List<Subfield> subfields = new ArrayList<>();
    for (JsonNode subfield : field.path("fields")) {
      subfields.add(new Subfield(textOf(subfield, "id"),
          textOf(subfield, "label"), textOf(subfield, "type")));
    }
    return subfields;
  }

  private static Object valueOf(JsonNode value) {
    if (value.isMissingNode() || value.isNull()) {
      return null;
    }
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    if (value.isNumber()) {
      return value.numberValue();
    }
    if (value.isArray()) {
      return itemsOf(value);
    }
    if (value.isObject()) {
      return rowOf(value);
    }
    return value.asText();
  }

  private static List<Object> itemsOf(JsonNode listed) {
    List<Object> items = new ArrayList<>();
    for (JsonNode item : listed) {
      items.add(valueOf(item));
    }
    return items;
  }

  private static Map<String, Object> rowOf(JsonNode row) {
    Map<String, Object> values = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> cell : row.properties()) {
      values.put(cell.getKey(), valueOf(cell.getValue()));
    }
    return values;
  }

  private static String textOf(JsonNode node, String field) {
    return node.path(field).asText("");
  }
}
