package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.REVIEWING;
import static dev.processplatform.board.core.application.service.CapacitySamples.TIMEOUT;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitRetried;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;

/** A nova tentativa da espera por vaga vencida (ADR 0042). */
class RetryCapacityWaitTest {

  private static final CardId CARD = new CardId("card-1");
  private static final Instant LONG_AGO = NOW.minus(Duration.ofHours(25));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final RetryCapacityWait retry = new RetryCapacityWait(
      purchases.grants, purchases.boards, purchases.cards, purchases.waits,
      TIMEOUT, CLOCK);

  private CardView retried(Optional<Revision> expected) {
    return await(retry.execute(new RetryCapacityWait.Command(
        new CardTarget(WORKSPACE, CARD, expected, REQUEST))));
  }

  /**
   * O cartão com a espera vencida, fora da fila, como o reconciliador a deixa.
   */
  private Card expired() {
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, LONG_AGO,
        "evt-a");
    CapacityWait wait = waiting.capacityWait().orElseThrow();
    await(purchases.waits.drop(WORKSPACE, ID, wait));
    Card expired = CardCapacityWaits.expire(waiting,
        new Authorship(WORKSPACE, Actor.system(), NOW)).state();
    purchases.cards.put(WORKSPACE, expired);
    return expired;
  }

  @Test
  void putsTheExpiredWaitBackAtTheEndOfTheQueueWithANewDeadline() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    expired();

    CardView view = retried(Optional.empty());

    CapacityWait wait = view.card().capacityWait().orElseThrow();
    assertEquals(CapacityWait.State.WAITING, wait.state());
    assertEquals(NOW, wait.since());
    assertEquals(NOW.plus(TIMEOUT), wait.deadline());
    assertEquals(TODO, view.card().column());
    assertEquals(List.of(new CapacityWaits.Queued(WORKSPACE, ID, wait)),
        purchases.waits.queued());
    assertEquals(List.of(new CapacityWaitRetried(
        PurchasesBoard.occurrence("card-1"), "run-card-1", REVIEWING,
        "c-doing", NOW.plus(TIMEOUT).toString())), purchases.log.facts());
  }

  @Test
  void refusesTheCardWhoseWaitIsStillInTheQueue() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    CapacitySamples.waiting(purchases, "card-1", 1, NOW, "evt-a");

    BoardError refusal = assertThrows(BoardError.class,
        () -> retried(Optional.empty()));

    assertEquals(BoardError.Code.CAPACITY_WAIT_NOT_EXPIRED, refusal.code());
  }

  @Test
  void refusesTheCardWithoutAWait() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    CapacitySamples.running(purchases, "card-1", TODO, 1);

    BoardError refusal = assertThrows(BoardError.class,
        () -> retried(Optional.empty()));

    assertEquals(BoardError.Code.CAPACITY_WAIT_NOT_EXPIRED, refusal.code());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void requiresThePermissionToUpdateTheBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    expired();

    BoardError refusal = assertThrows(BoardError.class,
        () -> retried(Optional.empty()));

    assertEquals(BoardError.Code.FORBIDDEN, refusal.code());
  }

  @Test
  void refusesTheRevisionThatIsNoLongerTheCurrentOne() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    Card expired = expired();

    Optional<Revision> stale = Optional.of(expired.revision().next());
    BoardError refusal = assertThrows(BoardError.class, () -> retried(stale));

    assertEquals(BoardError.Code.PRECONDITION_FAILED, refusal.code());
  }
}
