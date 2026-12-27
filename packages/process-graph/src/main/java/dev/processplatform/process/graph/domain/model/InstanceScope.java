package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * A raiz {@code repeticao} de uma instância da tarefa humana ou da aprovação
 * que se repete: os dados do {@link RepetitionScope} e mais as terminadas. O
 * item só existe quando as instâncias vêm de uma lista.
 */
public final class InstanceScope {

  public static final String TERMINATED = "terminadas";

  private InstanceScope() {
  }

  /** Os dados que a raiz oferece com a origem, na ordem em que se mostram. */
  public static Set<String> attributesOf(StepRepetition.Origin origin) {
    Set<String> attributes = new LinkedHashSet<>(RepetitionScope.ATTRIBUTES);
    if (origin != StepRepetition.Origin.LIST) {
      attributes.remove(RepetitionScope.ITEM_ATTRIBUTE);
    }
    attributes.add(TERMINATED);
    return Collections.unmodifiableSet(attributes);
  }

  /** Os valores pelo nome de cada um, na instância da posição. */
  static Map<String, Object> valuesOf(RunCollection collection, int index) {
    Map<String, Object> values = new LinkedHashMap<>();
    if (collection.hasItems()) {
      values.put(RepetitionScope.ITEM_ATTRIBUTE, collection.items().get(index));
    }
    values.put(RepetitionScope.NUMBER_ATTRIBUTE, (double) (index + 1));
    values.put(RepetitionScope.TOTAL_ATTRIBUTE,
        (double) collection.items().size());
    values.put(RepetitionScope.CREATED_ATTRIBUTE,
        (double) collection.nextIndex());
    values.put(RepetitionScope.ACTIVE_ATTRIBUTE,
        (double) collection.openItems().size());
    values.put(RepetitionScope.COMPLETED_ATTRIBUTE,
        (double) collection.completed());
    values.put(TERMINATED, (double) collection.repetition().terminated());
    return values;
  }
}
