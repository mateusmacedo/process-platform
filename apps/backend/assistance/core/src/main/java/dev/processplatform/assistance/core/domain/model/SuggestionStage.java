package dev.processplatform.assistance.core.domain.model;

import java.util.Optional;

/** O que se está fazendo com a sugestão que aguarda. */
public enum SuggestionStage {
  QUEUED("queued"),
  READING("reading"),
  CONSULTING("consulting"),
  ASSEMBLING(
      "assembling"),
  CHECKING("checking");

  private final String value;

  SuggestionStage(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<SuggestionStage> of(String value) {
    for (SuggestionStage stage : values()) {
      if (stage.value.equals(value)) {
        return Optional.of(stage);
      }
    }
    return Optional.empty();
  }
}
