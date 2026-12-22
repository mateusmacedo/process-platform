package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;

class AutomationSchedulesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-compras");
  private static final Instant CREATED = Instant.parse("2026-12-17T10:00:00Z");
  private static final Instant FIVE_PAST = Instant
      .parse("2026-12-17T10:05:00Z");
  private static final List<AutomationAction> ACTIONS = List.of(
      new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
          new ColumnTarget.Fixed(new ColumnId("c-doing"))));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);

  @Test
  void listsOnlyTheEnabledSchedulesWhoseFireHasPassed() {
    putSchedule("a-1", true, Duration.ofMinutes(5));
    putSchedule("a-2", false, Duration.ofMinutes(5));

    assertEquals(List.of(), await(automations.dueSchedules(
        FIVE_PAST.minusSeconds(1), 50)));
    assertEquals(List.of(new ScheduledAutomation(WORKSPACE, BOARD,
        new AutomationId("a-1"), FIVE_PAST)), await(
            automations
                .dueSchedules(FIVE_PAST, 50)));
  }

  @Test
  void theEarliestDueFiresComeFirstAndTheLimitCapsThem() {
    putSchedule("a-late", true, Duration.ofMinutes(10));
    putSchedule("a-early", true, Duration.ofMinutes(5));

    List<ScheduledAutomation> due = await(automations.dueSchedules(
        Instant.parse("2026-12-17T10:30:00Z"), 1));

    assertEquals(List.of(new AutomationId("a-early")),
        due.stream().map(ScheduledAutomation::id).toList());
  }

  @Test
  void anAdvanceWinsOnceAndTheFireLeavesTheDueList() {
    putSchedule("a-1", true, Duration.ofMinutes(5));
    ScheduledAutomation due = await(automations.dueSchedules(FIVE_PAST, 50))
        .get(0);
    Instant next = FIVE_PAST.plusSeconds(300);

    assertTrue(await(automations.advanceSchedule(due, next)));
    assertFalse(await(automations.advanceSchedule(due, next)));
    assertEquals(List.of(), await(automations.dueSchedules(FIVE_PAST, 50)));
    assertEquals(List.of(new ScheduledAutomation(WORKSPACE, BOARD,
        new AutomationId("a-1"), next)), await(
            automations.dueSchedules(next,
                50)));
  }

  @Test
  void aNonScheduleSaveDropsTheAutomationFromTheIndex() {
    putSchedule("a-1", true, Duration.ofMinutes(5));
    automations.put(WORKSPACE, automation("a-1", true,
        new AutomationTrigger.Event("card.moved", 1)));

    assertEquals(List.of(), await(automations.dueSchedules(FIVE_PAST, 50)));
  }

  private void putSchedule(String id, boolean enabled, Duration interval) {
    automations.put(WORKSPACE, automation(id, enabled,
        new AutomationTrigger.Schedule(interval, new ColumnId("c-todo"))));
  }

  private static Automation automation(String id, boolean enabled,
      AutomationTrigger trigger) {
    Definition definition = new Definition("Agenda " + id, enabled, trigger,
        Optional.empty(), ACTIONS);
    return new Automation(new AutomationId(id), BOARD, WORKSPACE,
        AutomationScope.BOARD, definition, CREATED, "p-ana", CREATED, "p-ana",
        new Revision(1));
  }
}
