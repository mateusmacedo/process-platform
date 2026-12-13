package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.playground.board.core.application.service.PurchasesBoard.DOING;
import static dev.playground.board.core.application.service.PurchasesBoard.DONE;
import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.NOW;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.BoardBindingVersion;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.CapacityWait;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardCapacityWaits;
import dev.playground.board.core.domain.model.CardFact.CapacityWaitEnded;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.RunReleased;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMilestones;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.Occurrence;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.RunCause;
import dev.playground.board.core.domain.model.RunId;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CloseCardRunTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(DOING));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final CloseCardRun closeCardRun = new CloseCardRun(purchases.boards,
      purchases.columns, purchases.cards, purchases.waits, CLOCK);

  @BeforeEach
  void storeTheRunningContract() {
    ExecutionSamples.store(purchases, running(DOING));
  }

  private static Card running(ColumnId column) {
    return ExecutionSamples.running(PurchasesBoard.card(CONTRACT, column, 1,
        Position.first(), "Contrato"), REVIEW, "run-1");
  }

  private Handling close(String run, RunCause cause) {
    return await(closeCardRun.execute(new CloseCardRun.Command(
        ExecutionSamples.delivery("evt-9"), new RunId(run), CONTRACT, cause)));
  }

  private Card contract() {
    return purchases.cards.get(WORKSPACE, CONTRACT);
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  private static RunReleased released(String cause) {
    return new RunReleased(new Occurrence(WORKSPACE.value(), "card-1",
        "system", NOW.toString()), "run-1", cause);
  }

  @Test
  void releasesTheRunOfTheCard() {
    Handling handling = close("run-1", RunCause.FAILED);

    assertEquals(Handling.applied("released"), handling);
    assertEquals(Optional.empty(), contract().run());
    assertEquals(DOING, contract().column());
    assertEquals(List.of(released("failed")), facts());
  }

  @Test
  void keepsTheRunOfANewerExecution() {
    Handling handling = close("run-0", RunCause.COMPLETED);

    assertEquals(Handling.Kind.IGNORED, handling.kind());
    assertEquals(new RunId("run-1"), contract().run().orElseThrow().run());
    assertTrue(facts().isEmpty());
  }

  @Test
  void ignoresACardThatDoesNotExist() {
    purchases.cards.clear();

    assertEquals(Handling.Kind.IGNORED,
        close("run-1", RunCause.COMPLETED).kind());
  }

  @Test
  void movesTheCardToTheDoneColumnWhenTheProcessCompletes() {
    purchases.storeRules(BoardRule.PROCESS_END_MOVES_CARD,
        BoardRule.DONE_WAITS_PROCESS);

    Handling handling = close("run-1", RunCause.COMPLETED);

    assertEquals(Handling.Kind.APPLIED, handling.kind());
    assertEquals(DONE, contract().column());
    assertEquals(Optional.empty(), contract().run());
    assertTrue(facts().get(0) instanceof CardMoved);
    assertEquals(released("completed"), facts().get(1));
  }

  @Test
  void onlyReleasesTheCardOfACancelledRun() {
    purchases.storeRules(BoardRule.PROCESS_END_MOVES_CARD);

    close("run-1", RunCause.CANCELLED);

    assertEquals(DOING, contract().column());
    assertEquals(List.of(released("cancelled")), facts());
  }

  @Test
  void onlyReleasesTheCardWhenTheRuleIsOff() {
    purchases.storeRules();

    close("run-1", RunCause.COMPLETED);

    assertEquals(DOING, contract().column());
    assertEquals(Optional.empty(), contract().run());
  }

  @Test
  void releasesTheCardEvenWhenTheDoneColumnRefusesIt() {
    purchases.storeRules(BoardRule.PROCESS_END_MOVES_CARD);
    purchases.storeColumn(DONE, Optional.empty(), false, true, 0);

    Handling handling = close("run-1", RunCause.COMPLETED);

    assertEquals("released; move refused with column_locked",
        handling.detail());
    assertEquals(DOING, contract().column());
    assertEquals(Optional.empty(), contract().run());
  }

  @Test
  void onlyReleasesTheCardAlreadyInTheDoneColumn() {
    purchases.storeRules(BoardRule.PROCESS_END_MOVES_CARD);
    purchases.cards.put(WORKSPACE, running(DONE));

    close("run-1", RunCause.COMPLETED);

    assertEquals(List.of(released("completed")), facts());
  }

  @Test
  void onlyReleasesTheCardOfABoardThatDoesNotExist() {
    purchases.boards.clear();

    assertEquals(Handling.applied("released"),
        close("run-1", RunCause.COMPLETED));
  }

  /** O contrato esperando vaga em "Feito", com a espera na fila. */
  private CapacityWait waitingForDone() {
    Card waiting = CardCapacityWaits.start(contract(),
        new CardMilestones.Target(new RunId("run-1"), "Aprovado", DONE),
        new IdempotencyKey("evt-0"), "correlation-run", Duration.ofHours(24),
        new Authorship(WORKSPACE, Actor.system(), NOW)).state();
    purchases.cards.put(WORKSPACE, waiting);
    CapacityWait wait = waiting.capacityWait().orElseThrow();
    purchases.waits.put(WORKSPACE, ID, wait);
    return wait;
  }

  private static CapacityWaitEnded runClosed() {
    return new CapacityWaitEnded(new Occurrence(WORKSPACE.value(), "card-1",
        "system", NOW.toString()), "run-1", "Aprovado", "c-done",
        CardCapacityWaits.RUN_CLOSED);
  }

  @Test
  void endsTheWaitOfTheClosedRunAndTakesItOutOfTheQueue() {
    waitingForDone();

    Handling handling = close("run-1", RunCause.CANCELLED);

    assertEquals(Handling.applied("released"), handling);
    assertEquals(Optional.empty(), contract().capacityWait());
    assertEquals(Optional.empty(), contract().run());
    assertEquals(List.of(runClosed(), released("cancelled")), facts());
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void endsTheWaitWhenTheEndOfTheProcessMovesTheCard() {
    purchases.storeRules(BoardRule.PROCESS_END_MOVES_CARD);
    waitingForDone();

    close("run-1", RunCause.COMPLETED);

    assertEquals(DONE, contract().column());
    assertEquals(Optional.empty(), contract().capacityWait());
    assertTrue(facts().contains(runClosed()));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void clearsTheExpiredWaitThatIsNoLongerQueued() {
    CapacityWait wait = waitingForDone();
    await(purchases.waits.drop(WORKSPACE, ID, wait));
    purchases.cards.put(WORKSPACE, CardCapacityWaits.expire(contract(),
        new Authorship(WORKSPACE, Actor.system(), NOW)).state());

    close("run-1", RunCause.FAILED);

    assertEquals(Optional.empty(), contract().capacityWait());
    assertEquals(List.of(runClosed(), released("failed")), facts());
  }
}
