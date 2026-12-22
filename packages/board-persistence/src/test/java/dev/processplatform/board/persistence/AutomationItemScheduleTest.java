package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
import dev.processplatform.board.core.domain.model.WorkspaceId;

class AutomationItemScheduleTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final AutomationId RULE = new AutomationId("a-1");
  private static final Instant CREATED = Instant.parse("2026-12-05T12:00:00Z");
  private static final List<AutomationAction> ACTIONS = List.of(
      new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
          new ColumnTarget.Fixed(new ColumnId("c-doing"))));

  @Test
  void aScheduledAndEnabledAutomationIndexesItsNextFire() {
    AutomationItem item = AutomationItem.of(WORKSPACE, automation(true,
        schedule(), CREATED), Revision.unsaved().next());

    assertEquals("SCHEDULE", item.getGsi6pk());
    assertEquals("2026-12-05T12:05:00Z", item.getGsi6sk());
  }

  @Test
  void aReEnabledScheduleIndexesTheFirstFireAfterTheSaveTime() {
    AutomationItem item = AutomationItem.of(WORKSPACE, automation(true,
        schedule(), CREATED.plusSeconds(30 * 60)), Revision.unsaved().next());

    assertEquals("2026-12-05T12:35:00Z", item.getGsi6sk());
  }

  @Test
  void aDisabledScheduleIsNotIndexed() {
    AutomationItem item = AutomationItem.of(WORKSPACE, automation(false,
        schedule(), CREATED), Revision.unsaved().next());

    assertNull(item.getGsi6pk());
    assertNull(item.getGsi6sk());
  }

  @Test
  void anEventAutomationIsNotIndexed() {
    AutomationItem item = AutomationItem.of(WORKSPACE, automation(true,
        new AutomationTrigger.Event("card.moved", 1), CREATED),
        Revision.unsaved().next());

    assertNull(item.getGsi6pk());
    assertNull(item.getGsi6sk());
  }

  private static AutomationTrigger.Schedule schedule() {
    return new AutomationTrigger.Schedule(Duration.ofMinutes(5),
        new ColumnId("c-todo"));
  }

  private static Automation automation(boolean enabled,
      AutomationTrigger trigger, Instant savedAt) {
    Definition definition = new Definition("Agenda", enabled, trigger,
        Optional.empty(), ACTIONS);
    return new Automation(RULE, BOARD, WORKSPACE, AutomationScope.BOARD,
        definition, CREATED, "p-ana", savedAt, "p-ana", Revision.unsaved());
  }
}
