package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;

import dev.processplatform.run.core.domain.model.BoundaryCycle;

/**
 * O ciclo de uma borda por tempo na projeção: o texto em ISO 8601, a ocorrência
 * que o relógio espera, a partir de 1, e o começo da contagem.
 */
public record BoundaryCycleView(String timeCycle, int occurrence,
    String startedAt) {

  static BoundaryCycleView of(BoundaryCycle cycle) {
    return new BoundaryCycleView(cycle.timeCycle(), cycle.occurrence(),
        cycle.startedAt().toString());
  }

  BoundaryCycle cycle() {
    return new BoundaryCycle(timeCycle, occurrence, Instant.parse(startedAt));
  }
}
