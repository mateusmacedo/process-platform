package dev.processplatform.assistance.core.application.service;

import java.time.Duration;

import dev.processplatform.assistance.core.domain.model.GateReason;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.UnknownData;

/** O que fazer com a sugestão depois de uma tentativa de gerar a proposta. */
sealed interface SuggestionOutcome {

  record Accepted(Proposal proposal) implements SuggestionOutcome {
  }

  record Cancelled() implements SuggestionOutcome {
  }

  record Failed(SuggestionFailure reason, UnknownData unknownData)
      implements
        SuggestionOutcome {

    Failed(SuggestionFailure reason) {
      this(reason, null);
    }
  }

  /** O que pode dar certo na próxima tentativa. */
  record Retryable(SuggestionFailure reason, Duration retryAfter)
      implements
        SuggestionOutcome {
  }

  record HeldElsewhere() implements SuggestionOutcome {
  }

  record EndedElsewhere() implements SuggestionOutcome {
  }

  static SuggestionOutcome of(GateReason reason) {
    return switch (reason) {
      case ENDED_ELSEWHERE -> new EndedElsewhere();
      case LEASE_LOST -> new HeldElsewhere();
      case ACCESS_UNAVAILABLE ->
        new Retryable(SuggestionFailure.ACCESS_UNAVAILABLE, Duration.ZERO);
      case STOP_REQUESTED -> new Cancelled();
      default -> new Failed(reason.failure().orElseThrow());
    };
  }
}
