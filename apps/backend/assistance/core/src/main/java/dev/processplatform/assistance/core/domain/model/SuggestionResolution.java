package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/** O que a pessoa fez com a sugestão que pediu. */
public enum SuggestionResolution {
  APPLIED("applied"),
  PARTIAL("partial"),
  DISCARDED("discarded"),
  OBSOLETE("obsolete");

  private final String value;

  SuggestionResolution(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<SuggestionResolution> of(String value) {
    return Arrays.stream(values())
        .filter(resolution -> resolution.value.equals(value)).findFirst();
  }
}
