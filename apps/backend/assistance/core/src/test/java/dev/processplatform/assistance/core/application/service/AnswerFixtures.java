package dev.processplatform.assistance.core.application.service;

import java.time.Duration;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.inference.domain.model.LoopLimits;

/** Os limites usados pelos testes da resposta. */
final class AnswerFixtures {

  static final Duration CALL_TIMEOUT = Duration.ofSeconds(45);
  static final LoopLimits LOOP = new LoopLimits(70, 8, 60, 3,
      Duration.ofSeconds(2));

  private AnswerFixtures() {
  }

  static AnswerLimits limits() {
    return limits(LOOP, 8_000, 60_000);
  }

  static AnswerLimits limits(LoopLimits loop, int readingLength,
      int contextLength) {
    return new AnswerLimits(2, CALL_TIMEOUT, Duration.ofMillis(1), 8_000, loop,
        readingLength, contextLength, Duration.ofMillis(5));
  }
}
