package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.util.Objects;

/**
 * O que limita um pedido: o tamanho do texto com as respostas, o do que vai ao
 * modelo, quanto a pessoa espera pela proposta e por quanto tempo ela vale.
 */
public record RequestLimits(int textLength, int contextLength,
    Duration timeout, Duration validity) {

  public RequestLimits {
    Objects.requireNonNull(timeout, "timeout");
    Objects.requireNonNull(validity, "validity");
  }
}
