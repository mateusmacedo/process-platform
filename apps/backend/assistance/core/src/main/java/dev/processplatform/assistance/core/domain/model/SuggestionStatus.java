package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Em que pé está a sugestão.
 *
 * <p>
 * NOTE: {@code EXPIRED} nunca é gravado: sai do relógio, na leitura.
 */
public enum SuggestionStatus {
  PENDING("pending"),
  READY("ready"),
  FAILED("failed"),
  CANCELLED("cancelled"),
  EXPIRED("expired");

  private final String value;

  SuggestionStatus(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<SuggestionStatus> of(String value) {
    return Arrays.stream(values()).filter(item -> item.value.equals(value))
        .findFirst();
  }
}
