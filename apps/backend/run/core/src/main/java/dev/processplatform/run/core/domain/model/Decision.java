package dev.processplatform.run.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A decisão de uma pessoa sobre a etapa de uma tarefa
 * ({@code task.decided.v1}), que o motor recebe e confere: concluir, escolher
 * as saídas ou acionar uma exceção presa à etapa, com os valores pelo id do
 * campo e a nota, e os ids dos campos que passaram sem a conferência da API
 * (ADR 0054).
 *
 * <p>
 * NOTE: o valor nulo fica no mapa, porque é um valor recusado pelo campo, e
 * não um campo sem valor.
 */
public record Decision(TaskId task, ActivationId activation, String step,
    Action action, List<String> exits, Map<String, Object> values,
    Optional<String> note, Optional<String> exception, Actor decidedBy,
    List<String> uncheckedFields) {

  public enum Action {
    COMPLETE("complete"),
    CHOOSE("choose"),
    RAISE("raise");

    private final String value;

    Action(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** A decisão sem campo que passou sem conferência. */
  public Decision(TaskId task, ActivationId activation, String step,
      Action action, List<String> exits, Map<String, Object> values,
      Optional<String> note, Optional<String> exception, Actor decidedBy) {
    this(task, activation, step, action, exits, values, note, exception,
        decidedBy, List.of());
  }

  public Decision {
    Objects.requireNonNull(task, "task");
    uncheckedFields = List.copyOf(uncheckedFields);
    Objects.requireNonNull(activation, "activation");
    Texts.require(step, "a etapa");
    Objects.requireNonNull(action, "action");
    exits = List.copyOf(exits);
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    note = Texts.optional(note);
    Objects.requireNonNull(exception, "exception");
    Objects.requireNonNull(decidedBy, "decidedBy");
    if (action == Action.CHOOSE && exits.isEmpty()) {
      throw new IllegalArgumentException("a escolha precisa de uma saída");
    }
    if ((action == Action.RAISE) != exception.isPresent()) {
      throw new IllegalArgumentException(
          "só o acionamento de exceção, e sempre, diz a exceção");
    }
  }
}
