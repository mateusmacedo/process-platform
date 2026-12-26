package dev.processplatform.run.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Os instantes do disparo de um evento de tempo: o previsto, o em que o relógio
 * foi armado e o em que ele disparou.
 */
public record TimerFiring(Instant dueAt, Instant armedAt, Instant firedAt) {

  public TimerFiring {
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(armedAt, "armedAt");
    Objects.requireNonNull(firedAt, "firedAt");
  }

  /**
   * Quanto o evento demorou a disparar.
   *
   * <p>
   * WHY: a data que já tinha passado quando o relógio armou dispara na hora, e
   * contar desde ela mostraria um atraso que não existiu.
   */
  public Duration delay() {
    return Duration.between(dueAt.isBefore(armedAt) ? armedAt : dueAt, firedAt);
  }
}
