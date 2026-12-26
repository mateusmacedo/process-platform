package dev.processplatform.run.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Os instantes do disparo de uma borda por tempo: o previsto, o em que o
 * relógio foi armado e o em que ela disparou. Na borda que se repete,
 * {@code occurrence} é o número da ocorrência que disparou.
 */
public record BoundaryFiring(Instant dueAt, Instant armedAt, Instant firedAt,
    Optional<Integer> occurrence) {

  public BoundaryFiring {
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(armedAt, "armedAt");
    Objects.requireNonNull(firedAt, "firedAt");
    Objects.requireNonNull(occurrence, "occurrence");
  }

  /** O disparo da borda que não se repete. */
  public BoundaryFiring(Instant dueAt, Instant armedAt, Instant firedAt) {
    this(dueAt, armedAt, firedAt, Optional.empty());
  }

  /**
   * Quanto a borda demorou a disparar.
   *
   * <p>
   * WHY: a data que já tinha passado quando o relógio armou dispara na hora, e
   * contar desde ela mostraria um atraso que não existiu. A ocorrência do ciclo
   * não vence antes do começo da contagem: se já tinha passado quando armou, o
   * atraso é de verdade, o do worker parado.
   */
  public Duration delay() {
    boolean pastDate = occurrence.isEmpty() && dueAt.isBefore(armedAt);
    return Duration.between(pastDate ? armedAt : dueAt, firedAt);
  }
}
