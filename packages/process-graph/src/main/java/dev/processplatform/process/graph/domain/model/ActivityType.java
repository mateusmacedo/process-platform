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
 * ela usa, os campos da entrada e da saída e os códigos de falha que ela pode
 * devolver. Prazo, tentativas e perfil de carga ficam com quem agenda a
 * atividade.
 *
 * <p>
 * NOTE: {@code connectionType} é o tipo das conexões do {@code process}
 * ({@code http}, {@code email}), aberto a tipos novos.
 * {@code guidedByOperation} marca a atividade cuja entrada, saída e falhas vêm
 * da operação que o bloco escolheu, e não do catálogo
 * ({@link ActivityInForce}).
 */
public record ActivityType(ActivityRef ref, String title,
    ActivityCategory category, String connectionType,
    List<ActivityField> input, List<ActivityField> output,
    List<String> failureCodes, boolean guidedByOperation) {

  /** O valor de {@code contract} no catálogo da atividade guiada. */
  public static final String OPERATION_CONTRACT = "operation";

  public ActivityType {
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(connectionType, "connectionType");
    input = List.copyOf(input);
    output = List.copyOf(output);
    failureCodes = List.copyOf(failureCodes);
    requireDistinctNames(ref, input);
    requireDistinctNames(ref, output);
  }

  /** A atividade com a entrada, a saída e as falhas do catálogo. */
  public ActivityType(ActivityRef ref, String title, ActivityCategory category,
      String connectionType, List<ActivityField> input,
      List<ActivityField> output, List<String> failureCodes) {
    this(ref, title, category, connectionType, input, output, failureCodes,
        false);
  }

  /** A atividade lida sem os códigos de falha dela. */
  public ActivityType(ActivityRef ref, String title, ActivityCategory category,
      String connectionType, List<ActivityField> input,
      List<ActivityField> output) {
    this(ref, title, category, connectionType, input, output, List.of());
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
