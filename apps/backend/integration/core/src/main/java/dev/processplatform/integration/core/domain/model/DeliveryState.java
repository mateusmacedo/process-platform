package dev.processplatform.integration.core.domain.model;

import java.util.Arrays;

import dev.processplatform.integration.core.IntegrationError;

/**
 * O estado de uma entrega. {@link #isOpen()} marca o que ainda vai ser enviado.
 */
public enum DeliveryState {
  PENDING("pending"),
  IN_PROGRESS("in_progress"),
  DELIVERED("delivered"),
  FAILED("failed");

  private final String value;

  DeliveryState(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public boolean isOpen() {
    return this == PENDING || this == IN_PROGRESS;
  }

  public static DeliveryState of(String value) {
    return Arrays.stream(values())
        .filter(state -> state.value.equals(value))
        .findFirst()
        .orElseThrow(() -> IntegrationError
            .invalidInput("Estado de entrega desconhecido: " + value + "."));
  }
}
