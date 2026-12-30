package dev.processplatform.task.core.domain.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.task.core.TaskError;

/**
 * O que a pessoa decidiu na etapa: concluir, escolher as saídas ou acionar uma
 * exceção presa à etapa, com os valores pelo id do campo e a nota.
 *
 * <p>
 * NOTE: o valor nulo fica no mapa, porque é um valor recusado pelo campo, e
 * não um campo sem valor. O formato vem da rota; aqui ficam as regras do
 * {@code task.decided.v1} que não dependem da etapa.
 */
public record TaskDecision(Action action, List<String> exits,
    Map<String, Object> values, Optional<String> note,
    Optional<String> exception) {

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

  public TaskDecision {
    Objects.requireNonNull(action, "action");
    exits = List.copyOf(exits);
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    note = Texts.optional(note);
    exception = Texts.optional(exception);
    if (new HashSet<>(exits).size() != exits.size()) {
      throw TaskError
          .invalidInput("Cada caminho só pode ser escolhido uma vez.");
    }
    if (action == Action.CHOOSE && exits.isEmpty()) {
      throw TaskError.invalidInput("Escolha ao menos um caminho.");
    }
    if ((action == Action.RAISE) != exception.isPresent()) {
      throw TaskError.invalidInput(
          "Só o acionamento de exceção, e sempre, indica a exceção.");
    }
  }

  /** A mesma decisão, sem os valores destes campos. */
  TaskDecision withValues(Map<String, Object> newValues) {
    return new TaskDecision(action, exits, newValues, note, exception);
  }

  TaskDecision without(Set<String> fieldIds) {
    Map<String, Object> kept = new LinkedHashMap<>(values);
    kept.keySet().removeAll(fieldIds);
    return new TaskDecision(action, exits, kept, note, exception);
  }
}
