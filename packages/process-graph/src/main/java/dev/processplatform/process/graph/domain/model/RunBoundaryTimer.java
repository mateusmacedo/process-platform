package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O relógio armado de uma borda: a etapa e a ficha da ativação, a borda e o
 * tempo dela. Fica no estado enquanto a atividade está ativa e o relógio não
 * venceu ({@link RunState#boundaryTimers}).
 */
public record RunBoundaryTimer(String step, String token, String exception,
    RunTimer timer) {

  public RunBoundaryTimer {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(exception, "exception");
    Objects.requireNonNull(timer, "timer");
  }

  boolean isOf(RunToken held, String boundaryId) {
    return token.equals(held.id()) && step.equals(held.ref())
        && exception.equals(boundaryId);
  }

  /** O mesmo relógio, na ficha que passou a representar a ativação. */
  RunBoundaryTimer carriedTo(String newToken) {
    return new RunBoundaryTimer(step, newToken, exception, timer);
  }

  /** O relógio da mesma borda e da mesma ativação, com outro tempo. */
  RunBoundaryTimer with(RunTimer other) {
    return new RunBoundaryTimer(step, token, exception, other);
  }
}
