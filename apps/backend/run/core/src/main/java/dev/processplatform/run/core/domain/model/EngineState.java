package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O estado da execução no motor: o que ele informa depois de pausar, retomar
 * ou encerrar, e o que ele descreve quando consultado. Em andamento, sobre uma
 * execução pausada, é a retomada.
 */
public sealed interface EngineState {

  record Running() implements EngineState {
  }

  record Paused() implements EngineState {
  }

  /**
   * Encerrada: cancelada, com falha ou concluída, com o desfecho e o motivo
   * quando há.
   */
  record Closed(Closing.Cause cause, Optional<Outcome> outcome,
      Optional<String> reason) implements EngineState {

    public Closed {
      Objects.requireNonNull(cause, "cause");
      Objects.requireNonNull(outcome, "outcome");
      reason = Texts.optional(reason);
    }
  }
}
