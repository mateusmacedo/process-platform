package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Um campo da entrada ou da saída de uma atividade do catálogo, no recorte do
 * ADR 0035: o nome pelo qual a entrada o recebe e as expressões o leem, o
 * título que a tela mostra, o tipo, se é obrigatório e, na lista fechada, os
 * valores aceitos.
 *
 * <p>
 * NOTE: {@code options} só tem valores no tipo {@link Type#CHOICE}.
 */
public record ActivityField(String name, String title, Type type,
    boolean required, List<String> options) implements ItemField {

  /**
   * Os tipos do recorte do ADR 0035, com o tipo do campo de etapa que lê o
   * valor ({@link StepField}).
   */
  public enum Type {
    TEXT("text"),
    NUMBER("number"),
    BOOLEAN("checkbox"),
    DATE("date"),
    CHOICE(StepField.CHOICE);

    private final String stepFieldType;

    Type(String stepFieldType) {
      this.stepFieldType = stepFieldType;
    }

    public String stepFieldType() {
      return stepFieldType;
    }
  }

  public ActivityField {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(type, "type");
    options = List.copyOf(options);
    if (name.isBlank()) {
      throw new IllegalArgumentException("o campo precisa de um nome");
    }
    if ((type == Type.CHOICE) == options.isEmpty()) {
      throw new IllegalArgumentException("o campo " + name
          + ": só a lista fechada tem valores, e ela precisa de algum");
    }
  }

  /** O campo sem lista fechada. */
  public static ActivityField of(String name, String title, Type type,
      boolean required) {
    return new ActivityField(name, title, type, required, List.of());
  }

  /** A lista fechada, com os valores aceitos. */
  public static ActivityField choice(String name, String title,
      boolean required, List<String> options) {
    return new ActivityField(name, title, Type.CHOICE, required, options);
  }

  /**
   * O campo como resultado da etapa, que as expressões leem pelo nome e que
   * a resolução de um incidente preenche ({@code etapas.<bloco>.<nome>}).
   */
  public StepField asResultField() {
    String label = title.isBlank() ? name : title;
    List<String> choices = type == Type.CHOICE ? options : null;
    return new StepField(name, label, type.stepFieldType(), required, choices,
        name, null);
  }
}
