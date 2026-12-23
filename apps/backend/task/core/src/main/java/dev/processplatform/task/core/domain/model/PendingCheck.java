package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import dev.processplatform.process.graph.domain.model.FieldCheck;

/** Um campo preenchido que ainda precisa do veredito da API. */
public record PendingCheck(String fieldId, String label, FieldCheck check,
    String value) {

  public PendingCheck {
    Texts.require(fieldId, "o id do campo");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(check, "check");
    Objects.requireNonNull(value, "value");
  }
}
