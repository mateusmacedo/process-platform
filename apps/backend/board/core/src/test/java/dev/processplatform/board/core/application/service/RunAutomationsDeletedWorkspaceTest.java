package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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

class RunAutomationsDeletedWorkspaceTest {

  private static final CardId CARD = new CardId("card-e");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final InMemoryAutomationExecutions executions = new InMemoryAutomationExecutions();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  @BeforeEach
  void anAutomationThatMovesTheCardOfTheFact() {
    purchases.cards.put(WORKSPACE,
        PurchasesBoard.card(CARD, TODO, 1, Position.first(), "Caixas"));
    Column todo = purchases.columns.get(WORKSPACE, TODO);
    purchases.columns.put(WORKSPACE, new Column(todo.id(), todo.board(),
        todo.name(), todo.position(), todo.wip(), todo.hidden(), todo.locked(),
        1, Optional.of(Position.first()), todo.revision()));
    purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
        BindingSamples.REVIEW, 2, BindingSamples.terms(DOING)));
    automations.put(WORKSPACE, new Automation(new AutomationId("auto-1"), ID,
        WORKSPACE, AutomationScope.BOARD,
        new Definition("Ao mover", true,
            new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
            List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Fixed(DOING)))),
        CLOCK.instant(), "p-ana", CLOCK.instant(), "p-ana", new Revision(1)));
  }

  private void run() {
    RunAutomations run = new RunAutomations(
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        purchases.cards,
        new AutomationRulePorts(automations, new FakeExpressionEngine(),
            purchases.validator),
        executions, CLOCK, new DeletedWorkspaces(closures, status));
    await(run.execute(new RunAutomations.Command(WORKSPACE, Optional.of(ID),
        new RunAutomations.Trigger("e-1", "card.moved", 1, "corr-1", 0,
            Optional.empty(), Optional.of(CARD)))));
  }

  @Test
  void runsNoActionInAMarkedWorkspace() {
    await(
        closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
            "evt-9", CLOCK.instant())));

    run();

    assertEquals(TODO, await(purchases.cards.find(WORKSPACE, CARD)).column());
  }

  @Test
  void asksOnlyTheMark() {
    status.deleted();

    run();

    assertEquals(DOING, await(purchases.cards.find(WORKSPACE, CARD)).column());
    assertEquals(0, status.questions());
  }
}
