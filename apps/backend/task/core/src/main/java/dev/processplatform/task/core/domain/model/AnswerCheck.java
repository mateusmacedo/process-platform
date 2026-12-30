package dev.processplatform.task.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.GroupRows;
import dev.processplatform.process.graph.domain.model.RowRules;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.task.core.TaskError;

/**
 * A conferência dos valores da decisão contra os campos visíveis: o
 * obrigatório precisa de valor, e o grupo tem cada linha conferida (ADR 0041).
 *
 * <p>
 * NOTE: a lista vazia conta como sem valor, como no interpretador, que confere
 * de novo o tipo dos demais campos. As linhas do grupo são lidas pela
 * {@link GroupRows}, a mesma da execução, para a pessoa saber na hora qual
 * linha corrigir.
 */
final class AnswerCheck {

  private AnswerCheck() {
  }

  /** A recusa, com o endereço de cada célula quando é de um grupo. */
  record Refusal(String message, List<TaskError.Field> fields) {

    Refusal(String message) {
      this(message, List.of());
    }
  }

  /** A recusa do primeiro campo que não serve, na ordem da tela. */
  static Optional<Refusal> refusal(List<StepField> fields,
      Map<String, Object> values, Set<String> hidden,
      Function<StepField, RowRules> rows) {
    for (StepField field : fields) {
      if (hidden.contains(field.id())) {
        continue;
      }
      Object value = values.get(field.id());
      Optional<Refusal> refusal = field.isGroup()
          ? groupRefusal(field, value, rows.apply(field))
          : missingRefusal(field, value);
      if (refusal.isPresent()) {
        return refusal;
      }
    }
    return Optional.empty();
  }

  private static Optional<Refusal> missingRefusal(StepField field,
      Object value) {
    return field.required() && isEmpty(value)
        ? Optional.of(new Refusal(missing(field.label())))
        : Optional.empty();
  }

  private static Optional<Refusal> groupRefusal(StepField group, Object value,
      RowRules rules) {
    GroupRows rows = GroupRows.read(group, value, rules);
    if (rows.ok()) {
      return Optional.empty();
    }
    List<TaskError.Field> problems = new ArrayList<>();
    for (int at = 0; at < rows.missing().size(); at++) {
      problems.add(new TaskError.Field(rows.missingAt().get(at),
          missing(rows.missing().get(at))));
    }
    for (int at = 0; at < rows.invalid().size(); at++) {
      problems.add(new TaskError.Field(rows.invalidAt().get(at),
          invalid(rows.invalid().get(at))));
    }
    return Optional.of(new Refusal(problems.get(0).message(), problems));
  }

  private static String missing(String label) {
    return "Preencha o campo " + label + ".";
  }

  private static String invalid(String label) {
    return "Corrija o valor do campo " + label + ".";
  }

  private static boolean isEmpty(Object value) {
    return value == null || value instanceof List<?> items && items.isEmpty();
  }
}
