package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class AutomationModelTest {

  @Test
  void refusesAnEmptyAutomationId() {
    assertThrows(IllegalArgumentException.class, () -> new AutomationId(" "));
  }

  @Test
  void recognizesTheIntegrationEventsAutomationsCanHear() {
    assertTrue(new AutomationTrigger.Event("run.closed", 1).isKnown());
    assertTrue(new AutomationTrigger.Event("task.decided", 1).isKnown());
    assertFalse(new AutomationTrigger.Event("run.closed", 2).isKnown());
  }

  @Test
  void schedulesAreBoundedFromAMinuteToThirtyOneDays() {
    assertFalse(schedule(Duration.ofSeconds(59)).isAllowed());
    assertTrue(schedule(Duration.ofMinutes(1)).isAllowed());
    assertTrue(schedule(Duration.ofDays(31)).isAllowed());
    assertFalse(schedule(Duration.ofDays(31).plusSeconds(1)).isAllowed());
  }

  @Test
  void nextFireIsTheFirstGridPointStrictlyAfterNow() {
    Instant anchor = Instant.parse("2026-12-17T10:00:00Z");
    AutomationTrigger.Schedule everyMinute = schedule(Duration.ofMinutes(1));
    assertEquals(Instant.parse("2026-12-17T10:01:00Z"),
        everyMinute.nextFireAfter(anchor, anchor));
    assertEquals(Instant.parse("2026-12-17T10:06:00Z"),
        everyMinute.nextFireAfter(anchor, Instant.parse(
            "2026-12-17T10:05:00Z")));
    assertEquals(Instant.parse("2026-12-17T10:06:00Z"),
        everyMinute.nextFireAfter(anchor, Instant.parse(
            "2026-12-17T10:05:30Z")));
  }

  @Test
  void nextFireTruncatesSubSecondNowToTheGrid() {
    Instant anchor = Instant.parse("2026-12-17T10:00:00Z");
    AutomationTrigger.Schedule everyMinute = schedule(Duration.ofMinutes(1));
    assertEquals(Instant.parse("2026-12-17T10:06:00Z"),
        everyMinute.nextFireAfter(anchor, Instant.parse(
            "2026-12-17T10:05:00.900Z")));
    assertEquals(Instant.parse("2026-12-17T10:05:00Z"),
        everyMinute.nextFireAfter(anchor, Instant.parse(
            "2026-12-17T10:04:59.900Z")));
  }

  @Test
  void aLateClockKeepsTheAnchorAsTheNextFire() {
    AutomationTrigger.Schedule everyMinute = schedule(Duration.ofMinutes(1));
    assertEquals(Instant.parse("2026-12-17T10:05:00Z"),
        everyMinute.nextFireAfter(Instant.parse("2026-12-17T10:05:00Z"),
            Instant.parse("2026-12-17T10:00:00Z")));
  }

  @Test
  void missedFiresDoNotAccumulate() {
    Instant anchor = Instant.parse("2026-12-17T10:00:00Z");
    AutomationTrigger.Schedule everyMinute = schedule(Duration.ofMinutes(1));
    assertEquals(anchor.plusSeconds(1001 * 60),
        everyMinute.nextFireAfter(anchor, anchor.plusSeconds(1000 * 60 + 30)));
  }

  @Test
  void theLongestIntervalStepsOverAMonth() {
    Instant anchor = Instant.parse("2026-12-17T10:00:00Z");
    assertEquals(Instant.parse("2027-01-17T10:00:00Z"),
        schedule(Duration.ofDays(31)).nextFireAfter(anchor,
            Instant.parse("2026-12-18T00:00:00Z")));
  }

  private static AutomationTrigger.Schedule schedule(Duration interval) {
    return new AutomationTrigger.Schedule(interval,
        new ColumnId("c-todo"));
  }

  @Test
  void theTemplatesAreFoundByTheirKey() {
    assertEquals(Optional.of("processEndMovesCard"), AutomationTemplate
        .find("processEndMovesCard").map(AutomationTemplate::key));
    assertEquals(Optional.empty(), AutomationTemplate.find("inexistente"));
  }

  @Test
  void anArchivedCardIsAKnownEventAndOnlyItsVersionOneIsKnown() {
    assertTrue(new AutomationTrigger.Event("card.archived", 1).isKnown());
    assertFalse(new AutomationTrigger.Event("card.archived", 2).isKnown());
  }

  @Test
  void theArchiveModelFollowsTheArchivedChildAndNotTheMove() {
    AutomationTemplate model = AutomationTemplate
        .find("parentFollowsArchivedChildren").orElseThrow();

    assertEquals(new AutomationTrigger.Event("card.archived", 1),
        model.definition().trigger());
    assertTrue(model.definition().condition().orElseThrow()
        .contains("entrada.cartao.irmaos.total ==")
        && model.definition().condition().orElseThrow()
            .contains("entrada.cartao.pai != \"\""));
  }

  @Test
  void theCatalogHoldsTheFourModelsThatLeftTheCode() {
    assertEquals(List.of("parentFollowsChildren",
        "parentFollowsArchivedChildren", "processEndMovesCard",
        "childInherits"),
        AutomationTemplate.catalog().stream().map(AutomationTemplate::key)
            .toList());
  }
}
