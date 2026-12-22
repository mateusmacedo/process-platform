package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Revision;

class ListAutomationExecutionsTest {

  private static final AutomationId AUTOMATION = new AutomationId("auto-1");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final InMemoryAutomationExecutions executions = new InMemoryAutomationExecutions();
  private final ListAutomationExecutions list = new ListAutomationExecutions(
      purchases.grants, purchases.boards, automations, executions);

  @Test
  void listsTheRecordedExecutionsOfTheAutomation() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    automations.put(WORKSPACE, automation());
    executions.recordExecution(WORKSPACE, ID,
        AutomationExecution.ran(AUTOMATION,
            "e-1", "card.moved", 0, NOW, List.of()),
        request().by(Actor.system()));

    ListAutomationExecutions.Command command = new ListAutomationExecutions.Command(
        WORKSPACE, ID, AUTOMATION, Optional.empty());
    var page = await(list.execute(command));

    assertEquals(1, page.executions().size());
    assertEquals("e-1", page.executions().get(0).eventId());
    assertNull(page.next());
  }

  @Test
  void refusesTheListWithoutTheReadPermission() {
    automations.put(WORKSPACE, automation());

    assertFails(Code.FORBIDDEN,
        list.execute(new ListAutomationExecutions.Command(
            WORKSPACE, ID, AUTOMATION, Optional.empty())));
  }

  @Test
  void answersNotFoundForAnAutomationOfTheBoardThatDoesNotExist() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.NOT_FOUND,
        list.execute(new ListAutomationExecutions.Command(
            WORKSPACE, ID, new AutomationId("auto-x"), Optional.empty())));
  }

  private static CommandRequest request() {
    return new CommandRequest(new IdempotencyKey("key-1"), "hash-1",
        "correlation-1");
  }

  private static Automation automation() {
    return new Automation(AUTOMATION, ID, WORKSPACE, AutomationScope.BOARD,
        new Automation.Definition("Reação", true,
            new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
            List.of(new AutomationAction.StartProcess(BindingSamples.REVIEW))),
        NOW, "p-ana", NOW,
        "p-ana", Revision.unsaved());
  }
}
