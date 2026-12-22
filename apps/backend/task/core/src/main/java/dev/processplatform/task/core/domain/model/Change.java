package dev.processplatform.task.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O estado novo de um agregado e os fatos da mudança. Sem fatos, nada mudou e
 * nada é gravado.
 */
public record Change<T>(T state, List<TaskFact> facts) {

  public Change {
    Objects.requireNonNull(state, "state");
    facts = List.copyOf(facts);
  }

  public static <T> Change<T> none(T state) {
    return new Change<>(state, List.of());
  }

  public static <T> Change<T> of(T state, TaskFact fact) {
    return new Change<>(state, List.of(fact));
  }

  public boolean isEmpty() {
    return facts.isEmpty();
  }
}
