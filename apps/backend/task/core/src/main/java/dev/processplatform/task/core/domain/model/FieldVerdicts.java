package dev.processplatform.task.core.domain.model;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import dev.processplatform.task.core.TaskError;

/**
 * O que os vereditos deixam a decisão fazer (ADR 0054): o campo recusado a
 * impede, e o sem resposta, só quando o desenho manda bloquear; o que passa sem
 * resposta fica marcado.
 */
final class FieldVerdicts {

  private static final String UNAVAILABLE = "A API que confere este campo não"
      + " respondeu.";

  private FieldVerdicts() {
  }

  /** Os ids, na ordem do formulário, dos campos que passam sem conferência. */
  static List<String> unchecked(List<PendingCheck> pending,
      Map<String, FieldVerdict> verdicts) {
    List<TaskError.Field> refused = new ArrayList<>();
    List<TaskError.Field> blocked = new ArrayList<>();
    List<String> unchecked = new ArrayList<>();
    for (PendingCheck check : pending) {
      FieldVerdict verdict = verdicts.get(check.fieldId());
      if (verdict == null) {
        throw new IllegalStateException(
            "decisão sem o veredito do campo " + check.fieldId());
      }
      if (verdict == FieldVerdict.REFUSED) {
        refused.add(new TaskError.Field(check.fieldId(),
            check.check().message()));
      }
      if (verdict == FieldVerdict.UNAVAILABLE) {
        if (check.check().blocksWhenUnavailable()) {
          blocked.add(new TaskError.Field(check.fieldId(), UNAVAILABLE));
        } else {
          unchecked.add(check.fieldId());
        }
      }
    }
    if (!refused.isEmpty()) {
      throw TaskError.fieldCheckRefused(refused);
    }
    if (!blocked.isEmpty()) {
      throw TaskError.fieldCheckUnavailable(blocked);
    }
    return unchecked;
  }
}
