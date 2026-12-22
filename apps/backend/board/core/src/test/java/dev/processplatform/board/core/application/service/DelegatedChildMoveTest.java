package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFact.TaskCompletionRequested;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.TaskResolution;
import dev.processplatform.board.core.domain.model.TaskState;
import io.smallrye.mutiny.Uni;

class DelegatedChildMoveTest {

  private static final CardId OWNER = new CardId("card-1");
  private static final CardId CHILD = new CardId("child-1");
  private static final TaskId TASK = new TaskId("run-1.token-3");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final MoveCard moveCard = new MoveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      purchases.tasks, CLOCK);

  @BeforeEach
  void storeTheDelegatedChild() {
    purchases.storeRules();
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.COMPLETE_TASKS);
    ExecutionSamples.store(purchases, ExecutionSamples.delegated(
        PurchasesBoard.card(CHILD, DOING, 2, Position.first(), "Revisar"),
        TASK, OWNER, "run-1"));
    answer(TaskState.OPEN, TaskResolution.COMPLETE, false);
  }

  private void answer(TaskState state, TaskResolution resolution,
      boolean requiredFields) {
    purchases.tasks.put(new ProcessTask(TASK, new RunId("run-1"), OWNER,
        "Revisar cláusulas", state, resolution, requiredFields));
  }

  private Uni<CardView> moveTo(CardId card, ColumnId target) {
    return moveCard.execute(new MoveCard.Command(WORKSPACE, card, target,
        Optional.empty(), Optional.empty(), REQUEST));
  }

  private CardView moveTheChildToDone() {
    return await(moveTo(CHILD, DONE));
  }

  private BoardError refusalToDone() {
    return assertThrows(BoardError.class,
        () -> await(moveTo(CHILD, DONE)));
  }

  private List<TaskCompletionRequested> requests() {
    List<TaskCompletionRequested> requests = new ArrayList<>();
    for (DomainFact fact : purchases.log.facts()) {
      if (fact instanceof TaskCompletionRequested requested) {
        requests.add(requested);
      }
    }
    return requests;
  }

  private ColumnId columnOfTheChild() {
    return purchases.cards.get(WORKSPACE, CHILD).column();
  }

  @Test
  void requestsTheCompletionOfTheStepWhenAPersonTakesTheChildToDone() {
    moveTheChildToDone();

    TaskCompletionRequested requested = requests().get(0);
    assertEquals(DONE, columnOfTheChild());
    assertEquals(TASK.value(), requested.taskId());
    assertEquals("run-1", requested.runId());
    assertEquals(CHILD.value(), requested.cardId());
    assertEquals("Revisar", requested.cardTitle());
    assertEquals(FixedGrants.ANA.value(), requested.occurrence().actor());
  }

  @Test
  void keepsTheLinkUntilTheTaskIsDecided() {
    moveTheChildToDone();

    assertTrue(purchases.cards.get(WORKSPACE, CHILD).delegation().isPresent());
  }

  @Test
  void refusesTheChildWhoseStepAsksForAChoice() {
    answer(TaskState.OPEN, TaskResolution.CHOOSE, false);

    BoardError error = refusalToDone();

    assertEquals(BoardError.Code.CARD_BLOCKED, error.code());
    assertEquals(DOING, columnOfTheChild());
  }

  @Test
  void refusesTheChildWhoseStepHasARequiredField() {
    answer(TaskState.OPEN, TaskResolution.COMPLETE, true);

    assertEquals(BoardError.Code.CARD_BLOCKED, refusalToDone().code());
  }

  @Test
  void refusesTheChildWhoseStepAsksForDataWhileTheRunIsPaused() {
    answer(TaskState.BLOCKED, TaskResolution.CHOOSE, false);

    assertEquals(BoardError.Code.CARD_BLOCKED, refusalToDone().code());
  }

  @Test
  void refusesTheChildWithRunPausedWhileTheRunIsPaused() {
    answer(TaskState.BLOCKED, TaskResolution.COMPLETE, false);

    assertEquals(BoardError.Code.RUN_PAUSED, refusalToDone().code());
    assertEquals(DOING, columnOfTheChild());
    assertEquals(List.of(), requests());
  }

  @Test
  void letsTheChildGoWithoutRequestWhenTheTaskWasAlreadyDecided() {
    answer(TaskState.DECIDED, TaskResolution.CHOOSE, true);

    moveTheChildToDone();

    assertEquals(DONE, columnOfTheChild());
    assertEquals(List.of(), requests());
  }

  @Test
  void letsTheChildGoWithoutRequestWhenTheTaskNoLongerExists() {
    purchases.tasks.put(new ProcessTask(new TaskId("run-1.token-9"),
        new RunId("run-1"), OWNER, "Outra", TaskState.OPEN));
    ExecutionSamples.store(purchases,
        ExecutionSamples.delegated(PurchasesBoard.card(new CardId("child-2"),
            DOING, 3, Position.first(), "Sem tarefa"),
            new TaskId("run-1.token-5"), OWNER, "run-1"));

    await(moveTo(new CardId("child-2"), DONE));

    assertEquals(List.of(), requests());
  }

  @Test
  void letsTheChildGoWithoutRequestWhenTheTaskIsOfAnotherRun() {
    purchases.tasks.put(new ProcessTask(TASK, new RunId("run-2"), OWNER,
        "Revisar cláusulas", TaskState.OPEN));

    moveTheChildToDone();

    assertEquals(List.of(), requests());
  }

  @Test
  void asksForThePermissionToCompleteTasks() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertEquals(BoardError.Code.FORBIDDEN, refusalToDone().code());
    assertEquals(DOING, columnOfTheChild());
  }

  @Test
  void answersTheFailureOfTheTaskServiceWithoutMovingTheChild() {
    purchases.tasks.failWith(BoardError.taskUnavailable("fora do ar"));

    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusalToDone().code());
    assertEquals(DOING, columnOfTheChild());
  }

  @Test
  void asksTheTaskServiceOnlyWhenTheChildEntersTheDoneColumn() {
    await(moveTo(CHILD, TODO));
    ExecutionSamples.store(purchases, PurchasesBoard.card(
        new CardId("card-9"), DOING, 4, Position.first(), "Comum"));
    await(moveTo(new CardId("card-9"), DONE));

    assertEquals(List.of(), purchases.tasks.asked());
  }
}
