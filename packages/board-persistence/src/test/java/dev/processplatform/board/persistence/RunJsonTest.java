package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.RunTrigger;

class RunJsonTest {

  private static final RunReservation RESERVED = new RunReservation(
      new RunId("run-1"), new BindingKey("contract-review"), 2,
      new ProcessVersionRef("p-buy", 3), RunTrigger.COLUMN, "p-ana",
      new IdempotencyKey("k-move"), Instant.parse("2026-12-15T12:00:00Z"));

  @Test
  void keepsTheRevisionOfTheLastMilestoneAnswered() {
    RunReservation answered = RESERVED.answering(9);

    String json = RunJson.write(answered);

    assertTrue(json.contains("\"milestoneVersion\":9"));
    assertEquals(answered, RunJson.read("run-1", json).orElseThrow());
  }

  @Test
  void writesTheReservationWithoutAMilestoneAsBefore() {
    String json = RunJson.write(RESERVED);

    assertFalse(json.contains("milestoneVersion"));
    assertEquals(RESERVED, RunJson.read("run-1", json).orElseThrow());
  }

  @Test
  void readsAReservationWrittenWithAFieldItDoesNotKnow() {
    String json = RunJson.write(RESERVED).replace("{", "{\"later\":true,");

    assertEquals(RESERVED, RunJson.read("run-1", json).orElseThrow());
  }
}
