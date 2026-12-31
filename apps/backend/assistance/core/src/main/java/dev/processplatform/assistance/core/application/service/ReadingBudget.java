package dev.processplatform.assistance.core.application.service;

import java.time.Duration;

/**
 * O que resta do prazo total de um pedido.
 *
 * <p>
 * WHY: conta pelo relógio monotônico, e não pelo {@code Clock}, que só data a
 * resposta e pode ser fixo.
 */
record ReadingBudget(ExplainPath.Deadlines deadlines, long startedNanos) {

  private static final Duration SHORTEST = Duration.ofMillis(1);

  static ReadingBudget startingNow(ExplainPath.Deadlines deadlines) {
    return new ReadingBudget(deadlines, System.nanoTime());
  }

  Duration left() {
    Duration left = deadlines.total()
        .minusNanos(System.nanoTime() - startedNanos);
    return left.compareTo(SHORTEST) < 0 ? SHORTEST : left;
  }

  Duration leftForTimeline() {
    Duration left = left();
    return left.compareTo(deadlines.timeline()) < 0
        ? left
        : deadlines.timeline();
  }
}
