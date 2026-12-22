package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Uma versão de atividade do catálogo, como a modelagem e a execução a leem
 * (ADR 0044): o nome e a versão, o título, a categoria, o tipo de conexão que
 * ela usa e os campos da entrada e da saída. Prazo, tentativas e perfil de
 * carga ficam com quem agenda a atividade.
 *
 * <p>
 * NOTE: {@code connectionType} é o tipo das conexões do {@code process}
 * ({@code http}, {@code email}), aberto a tipos novos.
 */
public record ActivityType(ActivityRef ref, String title,
    ActivityCategory category, String connectionType,
    List<ActivityField> input, List<ActivityField> output) {

  public ActivityType {
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(connectionType, "connectionType");
    input = List.copyOf(input);
    output = List.copyOf(output);
    requireDistinctNames(ref, input);
    requireDistinctNames(ref, output);
  }

  public boolean isMessage() {
    return category == ActivityCategory.MESSAGE;
  }

  /** O campo da entrada com o nome, ou vazio quando a entrada não o tem. */
  public Optional<ActivityField> inputField(String name) {
    for (ActivityField field : input) {
      if (field.name().equals(name)) {
        return Optional.of(field);
      }
    }
    return Optional.empty();
  }

  /** Os campos do resultado da etapa: as propriedades da saída, em ordem. */
  public List<StepField> resultFields() {
    List<StepField> fields = new ArrayList<>();
    for (ActivityField field : output) {
      fields.add(field.asResultField());
    }
    return fields;
  }

  private static void requireDistinctNames(ActivityRef ref,
      List<ActivityField> fields) {
    Set<String> names = new HashSet<>();
    for (ActivityField field : fields) {
      if (!names.add(field.name())) {
        throw new IllegalArgumentException("a atividade " + ref.text()
            + " repete o campo " + field.name());
      }
    }
  }
}
