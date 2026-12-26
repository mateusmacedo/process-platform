package dev.processplatform.run.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Os instantes do disparo de uma borda por tempo: o previsto, o em que o
 * relógio foi armado e o em que ela disparou.
 */
public record BoundaryFiring(Instant dueAt, Instant armedAt, Instant firedAt) {

  public BoundaryFiring {
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(armedAt, "armedAt");
    Objects.requireNonNull(firedAt, "firedAt");
  }

  /**
   * Quanto a borda demorou a disparar.
   *
   * <p>
   * WHY: a data que já tinha passado quando o relógio armou dispara na hora, e
   * contar desde ela mostraria um atraso que não existiu.
   */
  public Duration delay() {
    Instant expected = dueAt.isBefore(armedAt) ? armedAt : dueAt;
    return Duration.between(expected, firedAt);
  }
}
