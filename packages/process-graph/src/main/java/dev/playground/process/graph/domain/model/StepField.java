package dev.playground.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Campo que a pessoa preenche ao resolver uma etapa.
 *
 * <p>
 * NOTE: {@code type} é {@code text}, {@code long-text}, {@code number},
 * {@code date}, {@code choice} ou {@code checkbox}; {@code options} só existe
 * na lista ({@code choice}) e é {@code null} nos demais. {@code key} (nome nas
 * expressões) e {@code initial} (expressão do valor inicial) podem faltar.
 */
public record StepField(String id, String label, String type,
    boolean required, List<String> options, String key, String initial) {

  public static final String CHOICE = "choice";
  public static final Set<String> TYPES = Set.of("text", "long-text",
      "number", "date", CHOICE, "checkbox");

  public StepField {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(type, "type");
    options = options == null ? null : List.copyOf(options);
  }

  public static StepField of(String id, String label, String type) {
    return new StepField(id, label, type, false, null, null, null);
  }

  public StepField withOptions(List<String> newOptions) {
    return new StepField(id, label, type, required, newOptions, key, initial);
  }

  public StepField withKey(String newKey) {
    return new StepField(id, label, type, required, options, newKey,
        initial);
  }

  public StepField withInitial(String newInitial) {
    return new StepField(id, label, type, required, options, key,
        newInitial);
  }

  /**
   * Nome do campo nas mensagens: o rótulo ou, vazio, "Campo N" pela posição a
   * partir de 1.
   */
  public String nameAt(int position) {
    String name = Names.trim(label);
    return name.isEmpty() ? "Campo " + position : name;
  }

  /** Lista sem nenhuma opção escrita: o campo nunca recebe valor. */
  public boolean lacksOptions() {
    if (!CHOICE.equals(type)) {
      return false;
    }
    for (String option : options == null ? List.<String>of() : options) {
      if (!Names.trim(option).isEmpty()) {
        return false;
      }
    }
    return true;
  }
}
