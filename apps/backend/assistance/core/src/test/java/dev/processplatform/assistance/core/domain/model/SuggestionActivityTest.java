package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A etapa de quando uma tentativa começa. */
class SuggestionActivityTest {

  @Test
  void startsReadingOnTheFirstAttempt() {
    assertEquals(
        new SuggestionActivity(SuggestionStage.READING, null, 2),
        SuggestionActivity.queued().started());
  }

  @Test
  void keepsTheStageWhereThePreviousAttemptStopped() {
    SuggestionActivity stopped = new SuggestionActivity(
        SuggestionStage.ASSEMBLING, null, 5);

    assertEquals(stopped, stopped.started());
  }
}
