package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.application.service.RunScheduledAutomations.Outcome;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Report;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;

class RunScheduledAutomationsDeletedWorkspaceTest {

  private static final Instant CREATED = Instant.parse("2026-12-17T10:00:00Z");
  private static final Instant FIRE = CREATED.plus(Duration.ofMinutes(1));
  private static final CardId CARD = new CardId("card-1");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  @BeforeEach
  void aDueScheduleWithACard() {
    automations.put(WORKSPACE, new Automation(new AutomationId("a-agenda"),
        ID, WORKSPACE, AutomationScope.BOARD,
        new Definition("Agenda diária", true,
            new AutomationTrigger.Schedule(Duration.ofMinutes(1), TODO),
            Optional.empty(),
            List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Fixed(DOING)))),
        CREATED, "p-ana", CREATED, "p-ana", new Revision(1)));
    purchases.cards.put(WORKSPACE,
        PurchasesBoard.card(CARD, TODO, 1, Position.first(), "Caixa"));
    Column todo = purchases.columns.get(WORKSPACE, TODO);
    purchases.columns.put(WORKSPACE, new Column(todo.id(), todo.board(),
        todo.name(), todo.position(), todo.wip(), todo.hidden(), todo.locked(),
        1, Optional.of(Position.first()), todo.revision()));
  }

  private Report run() {
    Clock clock = Clock.fixed(FIRE, ZoneOffset.UTC);
    RunAutomations runs = new RunAutomations(
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        purchases.cards,
        new AutomationRulePorts(automations, new FakeExpressionEngine(),
            purchases.validator),
        new InMemoryAutomationExecutions(), clock, NoWorkspaceDeleted.check());
    return await(new RunScheduledAutomations(purchases.boards, purchases.cards,
        automations, runs, clock, new DeletedWorkspaces(closures, status),
        (workspace, cause) -> {
        }).execute(50));
  }

  private void assertNeitherRanNorAdvanced(Report report, Outcome expected) {
    assertEquals(expected, report.runs().get(0).outcome());
    assertEquals(TODO,
        await(purchases.cards.find(WORKSPACE, CARD)).column());
    assertEquals(1, await(automations.dueSchedules(FIRE, 50)).size());
  }

  @Test
  void doesNotFireForAMarkedWorkspace() {
    await(
        closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
            "evt-1", FIRE)));

    assertNeitherRanNorAdvanced(run(), Outcome.WORKSPACE_DELETED);
  }

  @Test
  void doesNotFireForAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertNeitherRanNorAdvanced(run(), Outcome.WORKSPACE_DELETED);
  }

  @Test
  void keepsTheScheduleForTheNextRoundWhenTheStatusIsNotAnswered() {
    status.unavailable();

    assertNeitherRanNorAdvanced(run(), Outcome.FAILED);
  }
}
