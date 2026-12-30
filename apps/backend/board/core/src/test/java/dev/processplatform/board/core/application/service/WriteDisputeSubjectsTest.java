package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.boardTarget;
import static dev.processplatform.board.core.application.service.PurchasesBoard.columnTarget;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.TaskAction;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.model.WriteSubject;

/** De que recurso e de que operação é a disputa que cada comando conta. */
class WriteDisputeSubjectsTest {

  private static final CardId COFFEE = new CardId("card-1");
  private static final TaskId TASK = new TaskId("run-1.token-3");
  private static final Optional<String> REQUESTED = Optional
      .of("correlation-1");

  private final PurchasesBoard purchases = new PurchasesBoard();

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  /** Outro pedido que grava antes só da primeira gravação do comando. */
  private static void once(Consumer<Runnable> interfere, Runnable change) {
    interfere.accept(() -> {
      interfere.accept(() -> {
      });
      change.run();
    });
  }

  private static WriteDispute settled(WriteSubject.Kind kind, String id,
      Optional<String> correlation) {
    return new WriteDispute(new WriteSubject(WORKSPACE, kind, id, correlation),
        2, false);
  }

  private void storeCoffee() {
    ExecutionSamples.store(purchases, PurchasesBoard.card(COFFEE, TODO, 1,
        Position.first(), "Café"));
  }

  @Test
  void aMoveIsOfTheCardOfTheRequest() {
    storeCoffee();
    purchases.cards
        .interfereWithMoves(() -> purchases.touchColumn(DOING));
    MoveCard moveCard = new MoveCard(purchases.grants, purchases.boards,
        purchases.columns, purchases.cards,
        new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
        purchases.tasks, CLOCK);

    assertFails(Code.CONFLICT,
        moveCard.execute(new MoveCard.Command(WORKSPACE, COFFEE, DOING,
            Optional.empty(), Optional.empty(), PurchasesBoard.REQUEST)));

    assertEquals(List.of(new WriteDispute(new WriteSubject(WORKSPACE,
        WriteSubject.Kind.CARD, "card-1", REQUESTED), WriteAttempts.ATTEMPTS,
        true)), purchases.cards.disputes());
  }

  @Test
  void aRuleIsOfTheBoard() {
    once(purchases.boards::interfere, purchases::touchBoard);

    await(new EnableBoardRule(purchases.grants, purchases.boards, CLOCK)
        .execute(new EnableBoardRule.Command(boardTarget(Optional.empty()),
            BoardRule.DONE_WAITS_BLOCKERS)));

    assertEquals(
        List.of(settled(WriteSubject.Kind.BOARD, ID.value(), REQUESTED)),
        purchases.boards.disputes());
  }

  @Test
  void aColumnIsOfItsBoard() {
    once(purchases.columns::interfere, () -> purchases.touchColumn(DOING));

    await(new LockColumn(purchases.grants, purchases.boards,
        purchases.columns, CLOCK)
        .execute(columnTarget(DOING, Optional.empty())));

    assertEquals(
        List.of(settled(WriteSubject.Kind.BOARD, ID.value(), REQUESTED)),
        purchases.boards.disputes());
  }

  @Test
  void aDecisionIsOfTheDelegatedTask() {
    purchases.storeRules();
    ExecutionSamples.store(purchases,
        ExecutionSamples.delegated(PurchasesBoard.card(COFFEE, DOING, 2,
            Position.first(), "Revisar"), TASK, new CardId("owner-1"),
            "run-1"));
    purchases.cards.delegate(WORKSPACE, TASK, COFFEE);
    once(purchases.cards::interfereWithMoves,
        () -> purchases.touchColumn(DONE));

    await(new FinishDelegatedCard(purchases.boards, purchases.columns,
        purchases.cards, CLOCK)
        .execute(new FinishDelegatedCard.Command(
            ExecutionSamples.delivery("evt-5"), TASK, TaskAction.COMPLETE)));

    assertEquals(
        List.of(settled(WriteSubject.Kind.TASK, TASK.value(),
            Optional.of("correlation-run"))),
        purchases.cards.disputes());
  }

  @Test
  void anAdmissionIsOfTheBoardWithoutAnOperation() {
    CapacitySamples.strict(purchases, DOING, 3, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, NOW.minusSeconds(60),
        "evt-a");
    AdmitCapacityWaits admit = new AdmitCapacityWaits(purchases.boards,
        purchases.columns, purchases.cards, purchases.waits, CLOCK,
        NoWorkspaceDeleted.check());
    AdmitCapacityWaits.Command opened = AdmitCapacityWaits.Command
        .inBoard(WORKSPACE, ID, DOING);
    once(purchases.waits::interfere, () -> await(admit.execute(opened)));

    await(admit.execute(opened));

    assertEquals(
        List.of(settled(WriteSubject.Kind.BOARD, ID.value(),
            Optional.empty())),
        purchases.cards.disputes());
  }

  @Test
  void anExpiryIsOfTheCardThatWaitsAndOfTheRequestThatOpenedTheWait() {
    CapacitySamples.strict(purchases, DOING, 1, 1);
    CapacitySamples.waiting(purchases, "card-1", 1,
        NOW.minus(Duration.ofHours(25)), "evt-a");
    once(purchases.waits::interfere, () -> purchases.touchCard(COFFEE));

    await(new ReconcileCapacityWaits(purchases.boards, purchases.columns,
        purchases.cards, purchases.waits, CLOCK, NoWorkspaceDeleted.check(),
        (workspace, cause) -> {
        }).execute());

    assertEquals(
        List.of(settled(WriteSubject.Kind.CARD, "card-1",
            Optional.of("correlation-card-1"))),
        purchases.cards.disputes());
  }
}
