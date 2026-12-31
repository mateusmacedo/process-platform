package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/** Um valor já escrito como texto, com o rótulo que a pessoa vê. */
public record LabelledValue(String label, String value) {

  public LabelledValue {
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(value, "value");
  }
}
