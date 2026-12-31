package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardFact.StepReleased;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.StepDelegation;
import dev.processplatform.board.core.domain.model.TaskAction;
import dev.processplatform.board.core.domain.model.TaskId;

class FinishDelegatedCardTest {

  private static final CardId OWNER = new CardId("card-1");
  private static final CardId CHILD = new CardId("child-1");
  private static final TaskId TASK = new TaskId("run-1.token-3");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FinishDelegatedCard finishDelegatedCard = new FinishDelegatedCard(
      purchases.boards, purchases.columns, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheDelegatedChild() {
    purchases.storeRules();
    ExecutionSamples.store(purchases, child(DOING));
    purchases.cards.delegate(WORKSPACE, TASK, CHILD);
  }

  private static Card child(ColumnId column) {
    return ExecutionSamples.delegated(PurchasesBoard.card(CHILD, column, 2,
        Position.first(), "Revisar"), TASK, OWNER, "run-1");
  }

  private Handling decide(TaskAction action) {
    return await(finishDelegatedCard.execute(new FinishDelegatedCard.Command(
        ExecutionSamples.delivery("evt-5"), TASK, action)));
  }

  private ColumnId columnOfTheChild() {
    return purchases.cards.get(WORKSPACE, CHILD).column();
  }

  private Optional<StepDelegation> linkOfTheChild() {
    return purchases.cards.get(WORKSPACE, CHILD).delegation();
  }

  private DomainFact lastFact() {
    List<DomainFact> facts = purchases.log.facts();
    return facts.get(facts.size() - 1);
  }

  @Test
  void movesTheChildToTheDoneColumnWhenTheStepIsCompleted() {
    Handling handling = decide(TaskAction.COMPLETE);

    assertEquals(Handling.applied("moved to done and link released"),
        handling);
    assertEquals(DONE, columnOfTheChild());
    assertEquals(Optional.empty(), linkOfTheChild());
  }

  @Test
  void recordsThatTheChildNoLongerExecutesTheStep() {
    decide(TaskAction.COMPLETE);

    StepReleased released = (StepReleased) lastFact();
    assertEquals(TASK.value(), released.taskId());
    assertEquals("run-1", released.runId());
    assertEquals("complete", released.action());
  }

  @Test
  void ignoresTheSameDecisionDeliveredAgain() {
    decide(TaskAction.COMPLETE);

    assertEquals(Handling.Kind.IGNORED, decide(TaskAction.COMPLETE).kind());
  }

  @Test
  void movesTheChildToTheDoneColumnWhenAnExitIsChosen() {
    decide(TaskAction.CHOOSE);

    assertEquals(DONE, columnOfTheChild());
  }

  @Test
  void keepsTheChildWorkingWithoutTheLinkWhenAnExceptionIsRaised() {
    assertEquals(Handling.applied("link released"), decide(TaskAction.RAISE));
    assertEquals(DOING, columnOfTheChild());
    assertEquals(Optional.empty(), linkOfTheChild());
    assertEquals("raise", ((StepReleased) lastFact()).action());
  }

  @Test
  void ignoresATaskThatWasNeverDelegated() {
    purchases.cards.clear();

    assertEquals(Handling.Kind.IGNORED, decide(TaskAction.COMPLETE).kind());
  }

  @Test
  void keepsTheLinkWhenTheRaisedExceptionLeavesTheStepOpen() {
    Handling handling = await(finishDelegatedCard
        .execute(new FinishDelegatedCard.Command(
            ExecutionSamples.delivery("evt-6"), TASK, TaskAction.RAISE,
            false)));

    assertEquals(Handling.Kind.IGNORED, handling.kind());
    assertEquals(TASK, linkOfTheChild().orElseThrow().task());
    assertEquals(DOING, columnOfTheChild());
  }

  @Test
  void ignoresAChildThatLeftTheBoard() {
    Card read = purchases.cards.get(WORKSPACE, CHILD);
    purchases.cards.put(WORKSPACE, CardArchiving
        .archiveWith(read, read, ExecutionSamples.BY_ANA).state());

    assertEquals(Handling.Kind.IGNORED, decide(TaskAction.COMPLETE).kind());
  }

  @Test
  void keepsTheChildWhenTheDoneColumnIsLocked() {
    purchases.storeColumn(DONE, Optional.empty(), false, true, 0);

    assertEquals(
        Handling.applied("link released; move refused with column_locked"),
        decide(TaskAction.COMPLETE));
    assertEquals(DOING, columnOfTheChild());
    assertEquals(Optional.empty(), linkOfTheChild());
  }

  @Test
  void onlyReleasesTheLinkOnABoardWithoutDoneColumn() {
    purchases.boards.put(PurchasesBoard.stored(1));

    assertEquals(Handling.applied("link released"),
        decide(TaskAction.COMPLETE));
    assertEquals(Optional.empty(), linkOfTheChild());
  }

  @Test
  void onlyReleasesTheLinkOfAChildAlreadyInTheDoneColumn() {
    purchases.cards.put(WORKSPACE, child(DONE));

    assertEquals(Handling.applied("link released"),
        decide(TaskAction.COMPLETE));
    assertEquals(DONE, columnOfTheChild());
    assertEquals(Optional.empty(), linkOfTheChild());
  }

  @Test
  void onlyReleasesTheLinkOfAChildOfABoardThatDoesNotExist() {
    purchases.boards.clear();

    assertEquals(Handling.applied("link released"),
        decide(TaskAction.COMPLETE));
    assertEquals(Optional.empty(), linkOfTheChild());
  }

  @Test
  void movesTheChildToDoneWhenTheRunClosedBeforeTheDecisionArrived() {
    purchases.cards.put(WORKSPACE, linkedToTheOwner());

    await(new ReleaseDelegatedSteps(purchases.cards, CLOCK)
        .execute(new ReleaseDelegatedSteps.Command(
            ExecutionSamples.delivery("evt-4"),
            new dev.processplatform.board.core.domain.model.RunId("run-1"),
            OWNER,
            dev.processplatform.board.core.domain.model.RunCause.COMPLETED)));
    decide(TaskAction.COMPLETE);

    assertEquals(DONE, columnOfTheChild());
    assertEquals(Optional.empty(), linkOfTheChild());
  }

  private static Card linkedToTheOwner() {
    return ExecutionSamples.delegated(PurchasesBoard.linked(CHILD, DOING, 2,
        "Revisar", Optional.of(OWNER), List.of(),
        dev.processplatform.board.core.domain.model.ChildCounts.none()), TASK,
        OWNER, "run-1");
  }
}
