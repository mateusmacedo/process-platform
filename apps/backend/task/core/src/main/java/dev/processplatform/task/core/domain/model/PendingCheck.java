package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.PendingQuestion;

/** Um campo preenchido que ainda precisa do veredito da API. */
public record PendingCheck(String fieldId, String label, FieldCheck check,
    String value, boolean cell) implements PendingQuestion {

  public PendingCheck {
    Texts.require(fieldId, "o id do campo");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(check, "check");
    Objects.requireNonNull(value, "value");
  }

  /** A conferência de um campo do topo. */
  public PendingCheck(String fieldId, String label, FieldCheck check,
      String value) {
    this(fieldId, label, check, value, false);
  }

  @Override
  public String address() {
    return fieldId;
  }
}
