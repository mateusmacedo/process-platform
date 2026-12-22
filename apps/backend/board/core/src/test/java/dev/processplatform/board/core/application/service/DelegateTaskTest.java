package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.CardFact.CardCreated;
import dev.processplatform.board.core.domain.model.CardFact.StepDelegated;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.StepDelegation;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.TaskState;
import dev.processplatform.board.core.domain.model.WipLimit;
import io.smallrye.mutiny.Uni;

class DelegateTaskTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final CardId CHILD = new CardId("child-1");
  private static final TaskId TASK = new TaskId("run-1.token-3");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(DOING));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private ProcessTask answered = task(TaskState.OPEN, "run-1", CONTRACT,
      " Revisar cláusulas ");
  private final DelegateTask delegateTask = new DelegateTask(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      (workspace, task) -> Uni.createFrom().item(() -> answered),
      () -> CHILD, CLOCK);

  @BeforeEach
  void storeTheRunningContract() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.COMPLETE_TASKS);
    ExecutionSamples.store(purchases, ExecutionSamples.running(PurchasesBoard
        .card(CONTRACT, DOING, 1, Position.first(), "Contrato"), REVIEW,
        "run-1"));
    purchases.boards.put(PurchasesBoard.stored(1));
  }

  private static ProcessTask task(TaskState state, String run, CardId card,
      String stepName) {
    return new ProcessTask(TASK, new RunId(run), card, stepName, state);
  }

  private Uni<CardView> delegate() {
    return delegateTask.execute(
        new DelegateTask.Command(WORKSPACE, CONTRACT, TASK, REQUEST));
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  @Test
  void createsTheChildAtTheEndOfTheOwnerColumnLinkedToTheTask() {
    CardView child = await(delegate());

    Card created = child.card();
    assertEquals(CHILD, created.id());
    assertEquals(DOING, created.column());
    assertEquals("Revisar cláusulas", created.title());
    assertEquals(Optional.of(CONTRACT), created.parent());
    assertEquals(Optional.of(new StepDelegation(TASK, CONTRACT,
        new RunId("run-1"))), created.delegation());
    assertEquals(CHILD, await(purchases.cards.delegatedTo(WORKSPACE, TASK)));
    assertEquals(1, purchases.cards.get(WORKSPACE, CONTRACT).children()
        .total());
    assertTrue(facts().get(0) instanceof CardCreated);
    assertEquals(new StepDelegated(occurrence("child-1"), TASK.value(),
        "card-1", "run-1"), facts().get(facts().size() - 1));
  }

  @Test
  void namesTheChildAfterAStepWithoutName() {
    answered = task(TaskState.OPEN, "run-1", CONTRACT, "  ");

    assertEquals(CardDelegating.UNNAMED_STEP, await(delegate()).card()
        .title());
  }

  @Test
  void asksForTheUpdateAndTheTaskPermissions() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN, delegate());
  }

  @Test
  void refusesATaskThatDoesNotExist() {
    answered = null;

    assertFails(Code.NOT_FOUND, delegate());
  }

  @Test
  void refusesATaskOfAnotherCard() {
    answered = task(TaskState.OPEN, "run-1", new CardId("card-9"), "Etapa");

    assertFails(Code.NOT_FOUND, delegate());
  }

  @Test
  void refusesATaskWhileTheRunIsPaused() {
    answered = task(TaskState.BLOCKED, "run-1", CONTRACT, "Etapa");

    assertFails(Code.RUN_PAUSED, delegate());
  }

  @Test
  void refusesADecidedTask() {
    answered = task(TaskState.DECIDED, "run-1", CONTRACT, "Etapa");

    assertFails(Code.TASK_CLOSED, delegate());
  }

  @Test
  void refusesATaskOfARunThatAlreadyEnded() {
    answered = task(TaskState.OPEN, "run-0", CONTRACT, "Etapa");

    assertFails(Code.TASK_CLOSED, delegate());
  }

  @Test
  void refusesATaskThatAnotherChildStillExecutes() {
    await(delegate());

    DelegateTask again = new DelegateTask(purchases.grants, purchases.boards,
        purchases.columns, purchases.cards,
        (workspace, task) -> Uni.createFrom().item(answered),
        () -> new CardId("child-2"), CLOCK);

    assertFails(Code.TASK_DELEGATED, again.execute(new DelegateTask.Command(
        WORKSPACE, CONTRACT, TASK, PurchasesBoard.REQUEST)));
  }

  @Test
  void delegatesAgainOnceTheChildLeftTheBoard() {
    Card first = await(delegate()).card();
    purchases.cards.put(WORKSPACE, CardArchiving
        .archiveWith(first, first, ExecutionSamples.BY_ANA).state());
    DelegateTask again = new DelegateTask(purchases.grants, purchases.boards,
        purchases.columns, purchases.cards,
        (workspace, task) -> Uni.createFrom().item(answered),
        () -> new CardId("child-2"), CLOCK);

    CardView second = await(again.execute(
        new DelegateTask.Command(WORKSPACE, CONTRACT, TASK, REQUEST)));

    assertEquals(new CardId("child-2"),
        await(purchases.cards.delegatedTo(WORKSPACE, TASK)));
    assertEquals(TASK, second.card().delegation().orElseThrow().task());
  }

  @Test
  void refusesWhenAnotherDelegationWinsTheTask() {
    Card rival = ExecutionSamples.delegated(PurchasesBoard.card(
        new CardId("child-9"), DOING, 7, Position.first(), "Outro"), TASK,
        CONTRACT, "run-1");
    purchases.cards.interfere(() -> {
      purchases.cards.put(WORKSPACE, rival);
      purchases.cards.delegate(WORKSPACE, TASK, rival.id());
    });

    assertFails(Code.TASK_DELEGATED, delegate());
  }

  @Test
  void refusesTheLockedColumnOfTheOwner() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 1);

    assertFails(Code.COLUMN_LOCKED, delegate());
  }

  @Test
  void refusesTheFullColumnOfTheOwnerUnderAHardLimit() {
    purchases.storeColumn(DOING, Optional.of(new WipLimit(1, true)), false,
        false, 1);

    assertFails(Code.COLUMN_WIP_LIMIT, delegate());
  }

  @Test
  void refusesAnOwnerWithoutRun() {
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(CONTRACT, DOING, 1,
        Position.first(), "Contrato"));

    assertFails(Code.TASK_CLOSED, delegate());
  }
}
