package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Como a execução terminou: concluída, com o desfecho nomeado do Fim;
 * cancelada; ou com falha. O motivo é o texto da falha ou o que a pessoa disse
 * ao cancelar, quando há.
 *
 * <p>
 * NOTE: só a execução concluída tem desfecho, porque só ela chegou a um Fim. É
 * dela também o Fim de término ({@code termination}), que falta quando os
 * caminhos acabaram sozinhos.
 */
public record Closing(Cause cause, Optional<Outcome> outcome,
    Optional<String> reason, Instant at, Optional<Termination> termination) {

  public enum Cause {
    COMPLETED("completed"),
    CANCELLED("cancelled"),
    FAILED("failed"),
    MIGRATED("migrated");

    private final String value;

    Cause(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public Closing {
    Objects.requireNonNull(cause, "cause");
    Objects.requireNonNull(outcome, "outcome");
    reason = Texts.optional(reason);
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(termination, "termination");
    if (outcome.isPresent() != (cause == Cause.COMPLETED)) {
      throw new IllegalArgumentException(
          "só a execução concluída tem desfecho: " + cause.value());
    }
    if (termination.isPresent() && cause != Cause.COMPLETED) {
      throw new IllegalArgumentException(
          "só a execução concluída tem Fim de término: " + cause.value());
    }
  }

  /** O encerramento sem Fim de término. */
  public Closing(Cause cause, Optional<Outcome> outcome,
      Optional<String> reason, Instant at) {
    this(cause, outcome, reason, at, Optional.empty());
  }
}
