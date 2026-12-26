package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * A instância da etapa que se repete, como o {@code task.dispatched.v1} a
 * traz; sem ela, a etapa não se repete.
 */
final class DispatchedInstance {

  private DispatchedInstance() {
  }

  static Optional<StepInstance> of(JsonNode repetition) {
    if (isAbsent(repetition)) {
      return Optional.empty();
    }
    return Optional.of(new StepInstance(
        MessageValues.named(StepRepetition.Mode.values(),
            StepRepetition.Mode::value,
            MessageValues.text(repetition, "mode")),
        Math.toIntExact(MessageValues.whole(repetition, "loopCounter")),
        Math.toIntExact(
            MessageValues.whole(repetition, "instancesToGenerate")),
        itemOf(repetition.path("item"))));
  }

  /** O item é {@code null} quando as instâncias não vêm de uma lista. */
  private static Object itemOf(JsonNode item) {
    if (isAbsent(item)) {
      return null;
    }
    return item.isObject() ? rowOf(item) : simple(item);
  }

  private static Map<String, Object> rowOf(JsonNode written) {
    Map<String, Object> row = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> cell : written.properties()) {
      row.put(cell.getKey(), simple(cell.getValue()));
    }
    return row;
  }

  private static Object simple(JsonNode value) {
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    return value.isNumber() ? value.numberValue() : value.asText();
  }

  private static boolean isAbsent(JsonNode node) {
    return node.isMissingNode() || node.isNull();
  }
}
