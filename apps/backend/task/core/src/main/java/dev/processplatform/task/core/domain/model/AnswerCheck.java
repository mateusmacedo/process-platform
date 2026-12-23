package dev.processplatform.task.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.GroupRows;
import dev.processplatform.process.graph.domain.model.StepField;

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

  /** A recusa do primeiro campo que não serve, na ordem da tela. */
  static Optional<String> refusal(List<StepField> fields,
      Map<String, Object> values, Set<String> hidden) {
    for (StepField field : fields) {
      if (hidden.contains(field.id())) {
        continue;
      }
      Object value = values.get(field.id());
      Optional<String> refusal = field.isGroup()
          ? groupRefusal(field, value)
          : missingRefusal(field, value);
      if (refusal.isPresent()) {
        return refusal;
      }
    }
    return Optional.empty();
  }

  private static Optional<String> missingRefusal(StepField field,
      Object value) {
    return field.required() && isEmpty(value)
        ? Optional.of(missing(field.label()))
        : Optional.empty();
  }

  private static Optional<String> groupRefusal(StepField group, Object value) {
    GroupRows rows = GroupRows.read(group, value);
    if (!rows.missing().isEmpty()) {
      return Optional.of(missing(rows.missing().get(0)));
    }
    if (!rows.invalid().isEmpty()) {
      return Optional
          .of("Corrija o valor do campo " + rows.invalid().get(0) + ".");
    }
    return Optional.empty();
  }

  private static String missing(String label) {
    return "Preencha o campo " + label + ".";
  }

  private static boolean isEmpty(Object value) {
    return value == null || value instanceof List<?> items && items.isEmpty();
  }
}
