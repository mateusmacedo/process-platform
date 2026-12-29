package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitEnded;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitExpired;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitJoined;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitRetried;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitStarted;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;

class CapacityWaitTest {

  private static final Instant AT = Instant.parse("2026-12-12T10:00:00Z");
  private static final Duration DAY = Duration.ofHours(24);
  private static final CardId CARD = new CardId("card-1");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final CardMilestones.Target TARGET = new CardMilestones.Target(
      new RunId("run-1"), "Em análise", DOING);
  private static final Authorship BY_SYSTEM = new Authorship(
      new WorkspaceId("w-1"), Actor.system(), AT);
  private static final Occurrence OCCURRED = new Occurrence("w-1", "card-1",
      "system", AT.toString());
  private static final CardMilestones.Request SECOND = new CardMilestones.Request(
      "Conferido", new IdempotencyKey("evt-2"), "correlation-2");

  private static Card card() {
    return new Card(CARD, new BoardId("b-1"), new ColumnId("c-todo"), 1,
        Position.first(), "Contrato", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, new Revision(1));
  }

  private static Card waiting() {
    return CardCapacityWaits.start(card(), TARGET, new IdempotencyKey("evt-1"),
        "correlation-1", DAY, BY_SYSTEM).state();
  }

  @Test
  void startsTheWaitAtTheInstantOfTheChangeWithTheDeadlineAfterIt() {
    Change<Card> started = CardCapacityWaits.start(card(), TARGET,
        new IdempotencyKey("evt-1"), "correlation-1", DAY, BY_SYSTEM);

    CapacityWait wait = started.state().capacityWait().orElseThrow();
    assertEquals(new CapacityWait(DOING, "Em análise", new RunId("run-1"),
        CARD, new IdempotencyKey("evt-1"), "correlation-1", AT, AT.plus(DAY),
        CapacityWait.State.WAITING), wait);
    assertEquals(List.of(new CapacityWaitStarted(OCCURRED, "run-1",
        "Em análise", "c-doing", AT.plus(DAY).toString())), started.facts());
    assertEquals(TARGET, wait.targetOf(wait.opening()));
    assertTrue(wait.answers(new IdempotencyKey("evt-1")));
    assertFalse(wait.answers(new IdempotencyKey("evt-2")));
  }

  @Test
  void isOverdueOnlyWhileWaitingFromTheDeadlineOn() {
    CapacityWait wait = waiting().capacityWait().orElseThrow();

    assertFalse(wait.isOverdueAt(AT.plus(DAY).minusSeconds(1)));
    assertTrue(wait.isOverdueAt(AT.plus(DAY)));
    assertFalse(wait.expired().isOverdueAt(AT.plus(DAY)));
  }

  @Test
  void expiresTheWaitingWaitOutOfTheQueue() {
    Change<Card> expired = CardCapacityWaits.expire(waiting(), BY_SYSTEM);

    CapacityWait wait = expired.state().capacityWait().orElseThrow();
    assertTrue(wait.isExpired());
    assertFalse(wait.isWaiting());
    assertEquals(List.of(new CapacityWaitExpired(OCCURRED, "run-1",
        "Em análise", "c-doing")), expired.facts());
  }

  @Test
  void refusesToExpireACardWithoutAWaitInTheQueue() {
    Card expired = CardCapacityWaits.expire(waiting(), BY_SYSTEM).state();

    assertThrows(IllegalStateException.class,
        () -> CardCapacityWaits.expire(expired, BY_SYSTEM));
    Card withoutWait = card();
    assertThrows(IllegalStateException.class,
        () -> CardCapacityWaits.expire(withoutWait, BY_SYSTEM));
  }

  @Test
  void retriesTheExpiredWaitWithANewArrivalAndDeadline() {
    Card expired = CardCapacityWaits.expire(waiting(), BY_SYSTEM).state();
    Instant later = AT.plus(Duration.ofHours(30));
    Authorship byAna = new Authorship(new WorkspaceId("w-1"),
        Actor.of(new PersonId("p-ana")), later);

    Change<Card> retried = CardCapacityWaits.retry(expired, DAY, byAna);

    CapacityWait wait = retried.state().capacityWait().orElseThrow();
    assertTrue(wait.isWaiting());
    assertEquals(later, wait.since());
    assertEquals(later.plus(DAY), wait.deadline());
    assertEquals(List.of(new CapacityWaitRetried(
        new Occurrence("w-1", "card-1", "p-ana", later.toString()), "run-1",
        "Em análise", "c-doing", later.plus(DAY).toString())),
        retried.facts());
  }

  @Test
  void refusesToRetryAWaitThatHasNotExpired() {
    Card waiting = waiting();
    BoardError stillWaiting = assertThrows(BoardError.class,
        () -> CardCapacityWaits.retry(waiting, DAY, BY_SYSTEM));
    Card neverWaited = card();
    BoardError none = assertThrows(BoardError.class,
        () -> CardCapacityWaits.retry(neverWaited, DAY, BY_SYSTEM));

    assertEquals(BoardError.Code.CAPACITY_WAIT_NOT_EXPIRED,
        stillWaiting.code());
    assertEquals(BoardError.Code.CAPACITY_WAIT_NOT_EXPIRED, none.code());
  }

  @Test
  void requeuesTheExpiredWaitWithTheNewRequestAtTheEndOfTheQueue() {
    Card expired = CardCapacityWaits.expire(waiting(), BY_SYSTEM).state();
    Instant later = AT.plus(Duration.ofHours(30));
    Authorship bySystemLater = new Authorship(new WorkspaceId("w-1"),
        Actor.system(), later);
    Occurrence occurredLater = new Occurrence("w-1", "card-1", "system",
        later.toString());

    Change<Card> requeued = CardCapacityWaits.requeueWith(expired, SECOND,
        DAY, bySystemLater);

    CapacityWait wait = requeued.state().capacityWait().orElseThrow();
    assertTrue(wait.isWaiting());
    assertEquals(later, wait.since());
    assertEquals(later.plus(DAY), wait.deadline());
    assertEquals(List.of(new CardMilestones.Request("Em análise",
        new IdempotencyKey("evt-1"), "correlation-1"), SECOND),
        wait.requests());
    assertEquals(List.of(
        new CapacityWaitRetried(occurredLater, "run-1", "Em análise",
            "c-doing", later.plus(DAY).toString()),
        new CapacityWaitJoined(occurredLater, "run-1", "Conferido",
            "c-doing")),
        requeued.facts());
  }

  @Test
  void refusesToRequeueAWaitThatHasNotExpired() {
    Card stillWaiting = waiting();
    Card withoutWait = card();

    BoardError inTheQueue = assertThrows(BoardError.class,
        () -> CardCapacityWaits.requeueWith(stillWaiting, SECOND, DAY,
            BY_SYSTEM));
    BoardError none = assertThrows(BoardError.class,
        () -> CardCapacityWaits.requeueWith(withoutWait, SECOND, DAY,
            BY_SYSTEM));

    assertEquals(BoardError.Code.CAPACITY_WAIT_NOT_EXPIRED, inTheQueue.code());
    assertEquals(BoardError.Code.CAPACITY_WAIT_NOT_EXPIRED, none.code());
  }

  @Test
  void isExpiredOnlyForTheRunThatOpenedTheWait() {
    CapacityWait inTheQueue = waiting().capacityWait().orElseThrow();
    CapacityWait expired = inTheQueue.expired();

    assertTrue(expired.isExpiredOf(new RunId("run-1")));
    assertFalse(expired.isExpiredOf(new RunId("run-2")));
    assertFalse(inTheQueue.isExpiredOf(new RunId("run-1")));
  }

  @Test
  void endsTheWaitWithTheOutcome() {
    Change<Card> ended = CardCapacityWaits.end(waiting(),
        CardCapacityWaits.ADMITTED, BY_SYSTEM);

    assertEquals(Optional.empty(), ended.state().capacityWait());
    assertEquals(List.of(new CapacityWaitEnded(OCCURRED, "run-1",
        "Em análise", "c-doing", "admitted")), ended.facts());
    Card withoutWait = card();
    assertThrows(IllegalStateException.class,
        () -> CardCapacityWaits.end(withoutWait, "admitted", BY_SYSTEM));
  }

  private static Card joined() {
    return CardCapacityWaits.join(waiting(), SECOND, BY_SYSTEM).state();
  }

  private static Occurrence answering(String event, String correlation) {
    return OCCURRED.causedBy(new Causation(event, correlation));
  }

  @Test
  void joinsTheRequestOfTheSameColumnWithoutChangingTheArrival() {
    Change<Card> joined = CardCapacityWaits.join(waiting(), SECOND,
        BY_SYSTEM);

    CapacityWait wait = joined.state().capacityWait().orElseThrow();
    assertEquals(List.of(new CardMilestones.Request("Em análise",
        new IdempotencyKey("evt-1"), "correlation-1"), SECOND),
        wait.requests());
    assertEquals(AT, wait.since());
    assertEquals("Em análise", wait.milestone());
    assertTrue(wait.answers(new IdempotencyKey("evt-2")));
    assertEquals(List.of(new CapacityWaitJoined(OCCURRED, "run-1",
        "Conferido", "c-doing")), joined.facts());
    Card withoutWait = card();
    assertThrows(IllegalStateException.class,
        () -> CardCapacityWaits.join(withoutWait, SECOND, BY_SYSTEM));
  }

  @Test
  void answersEveryRequestAppliedWithItsOwnCauseWhenAdmitted() {
    Change<Card> admitted = CardCapacityWaits.admit(joined(), BY_SYSTEM);

    assertEquals(Optional.empty(), admitted.state().capacityWait());
    assertEquals(List.of(
        new CapacityWaitEnded(OCCURRED, "run-1", "Em análise", "c-doing",
            "admitted"),
        new MilestoneApplied(answering("evt-1", "correlation-1"), "run-1",
            "card-1", "Em análise", "applied", "c-doing"),
        new MilestoneApplied(answering("evt-2", "correlation-2"), "run-1",
            "card-1", "Conferido", "applied", "c-doing")),
        admitted.facts());
  }

  @Test
  void answersEveryRequestRefusedWithTheCodeOfTheRule() {
    Change<Card> refused = CardCapacityWaits.refused(joined(),
        "column_locked", BY_SYSTEM);

    assertEquals(List.of(
        new CapacityWaitEnded(OCCURRED, "run-1", "Em análise", "c-doing",
            "column_locked"),
        new MilestoneRefused(answering("evt-1", "correlation-1"), "run-1",
            "card-1", "Em análise", "refused", "c-doing", "column_locked"),
        new MilestoneRefused(answering("evt-2", "correlation-2"), "run-1",
            "card-1", "Conferido", "refused", "c-doing", "column_locked")),
        refused.facts());
  }

  @Test
  void answersEveryRequestSupersededWhenAnotherColumnReplacesTheWait() {
    Change<Card> superseded = CardCapacityWaits.supersede(joined(),
        BY_SYSTEM);

    assertEquals(new CapacityWaitEnded(OCCURRED, "run-1", "Em análise",
        "c-doing", "superseded"), superseded.facts().get(0));
    assertEquals(new MilestoneRefused(answering("evt-2", "correlation-2"),
        "run-1", "card-1", "Conferido", "refused", "c-doing",
        "milestone_superseded"), superseded.facts().get(2));
  }

  @Test
  void tellsTheSameEntryOfTheQueueByCardColumnAndArrival() {
    CapacityWait wait = waiting().capacityWait().orElseThrow();
    CapacityWait withMore = joined().capacityWait().orElseThrow();
    CapacityWait later = new CapacityWait(DOING, "Em análise",
        new RunId("run-1"), CARD, new IdempotencyKey("evt-1"),
        "correlation-1", AT.plusSeconds(1), AT.plus(DAY),
        CapacityWait.State.WAITING);
    CapacityWait elsewhere = new CapacityWait(new ColumnId("c-done"),
        "Em análise", new RunId("run-1"), CARD, new IdempotencyKey("evt-1"),
        "correlation-1", AT, AT.plus(DAY), CapacityWait.State.WAITING);
    CapacityWait another = new CapacityWait(DOING, "Em análise",
        new RunId("run-1"), new CardId("card-2"), new IdempotencyKey("evt-1"),
        "correlation-1", AT, AT.plus(DAY), CapacityWait.State.WAITING);

    assertTrue(wait.isSameEntry(withMore));
    assertFalse(wait.isSameEntry(later));
    assertFalse(wait.isSameEntry(elsewhere));
    assertFalse(wait.isSameEntry(another));
    assertFalse(wait.isSameEntry(wait.expired()));
    assertFalse(wait.expired().isSameEntry(wait));
  }

  @Test
  void refusesAWaitWithoutRequests() {
    RunId run = new RunId("run-1");
    List<CardMilestones.Request> none = List.of();
    Instant deadline = AT.plus(DAY);
    assertThrows(IllegalArgumentException.class,
        () -> new CapacityWait(DOING, run, CARD, none, AT, deadline,
            CapacityWait.State.WAITING));
  }

  @Test
  void namesTheFactsOfTheWait() {
    assertEquals("card.capacity-wait-started.v1",
        new CapacityWaitStarted(OCCURRED, "r", "m", "c", "d").type());
    assertEquals("card.capacity-wait-expired.v1",
        new CapacityWaitExpired(OCCURRED, "r", "m", "c").type());
    assertEquals("card.capacity-wait-retried.v1",
        new CapacityWaitRetried(OCCURRED, "r", "m", "c", "d").type());
    assertEquals("card.capacity-wait-ended.v1",
        new CapacityWaitEnded(OCCURRED, "r", "m", "c", "o").type());
    assertEquals("card.capacity-wait-joined.v1",
        new CapacityWaitJoined(OCCURRED, "r", "m", "c").type());
  }

  @Test
  void refusesADeadlineBeforeTheArrival() {
    RunId run = new RunId("run-1");
    IdempotencyKey key = new IdempotencyKey("evt-1");
    Instant deadline = AT.minusSeconds(1);
    assertThrows(IllegalArgumentException.class,
        () -> new CapacityWait(DOING, "Em análise", run, CARD, key,
            "correlation-1", AT, deadline, CapacityWait.State.WAITING));
  }

  @Test
  void refusesTheWaitOfAnotherCard() {
    CapacityWait other = new CapacityWait(DOING, "Em análise",
        new RunId("run-1"), new CardId("card-2"), new IdempotencyKey("evt-1"),
        "correlation-1", AT, AT.plus(DAY), CapacityWait.State.WAITING);

    Card card = card();
    Optional<CapacityWait> otherWait = Optional.of(other);
    assertThrows(IllegalArgumentException.class,
        () -> card.withCapacityWait(otherWait));
  }

  @Test
  void readsTheStateByName() {
    assertEquals(Optional.of(CapacityWait.State.WAITING),
        CapacityWait.State.of("waiting"));
    assertEquals(Optional.of(CapacityWait.State.EXPIRED),
        CapacityWait.State.of("expired"));
    assertEquals(Optional.empty(), CapacityWait.State.of("lost"));
    assertEquals("expired", CapacityWait.State.EXPIRED.value());
  }

  @Test
  void readsTheOptionOfTheBindingForTheFullColumn() {
    assertEquals(AutomatedMoveAtCapacity.WAIT,
        AutomatedMoveAtCapacity.of("wait"));
    assertEquals("exceed", AutomatedMoveAtCapacity.EXCEED.value());
    BoardError invalid = assertThrows(BoardError.class,
        () -> AutomatedMoveAtCapacity.of("queue"));
    assertEquals(BoardError.Code.INVALID_INPUT, invalid.code());
  }

  @Test
  void passesTheLimitByDefaultAndWaitsOnlyWhenTheBindingSays() {
    BindingTrigger trigger = new BindingTrigger.ByColumn(new ColumnId("c-todo"),
        CardTypeMatch.any());
    ProcessVersionRef process = new ProcessVersionRef("proc-1", 1);
    BindingTerms exceeding = new BindingTerms(trigger, process, List.of(),
        List.of(), ManualColumnChanges.ALLOWED);
    BindingTerms waiting = new BindingTerms(trigger, process, List.of(),
        List.of(), ManualColumnChanges.ALLOWED, AutomatedMoveAtCapacity.WAIT);

    assertEquals(AutomatedMoveAtCapacity.EXCEED, exceeding.atCapacity());
    assertFalse(exceeding.waitsAtCapacity());
    assertTrue(waiting.waitsAtCapacity());
  }

  @Test
  void tellsWhetherTheHardLimitLetsAnotherCardIn() {
    assertTrue(column(Optional.empty(), 5).hasRoomUnderStrictLimit());
    assertTrue(column(Optional.of(new WipLimit(1, false)), 3)
        .hasRoomUnderStrictLimit());
    assertTrue(column(Optional.of(new WipLimit(2, true)), 1)
        .hasRoomUnderStrictLimit());
    assertFalse(column(Optional.of(new WipLimit(2, true)), 2)
        .hasRoomUnderStrictLimit());
    assertTrue(column(Optional.of(new WipLimit(2, true)), 0).hasStrictLimit());
    assertFalse(column(Optional.of(new WipLimit(2, false)), 0)
        .hasStrictLimit());
  }

  private static Column column(Optional<WipLimit> wip, int occupancy) {
    return new Column(DOING, new BoardId("b-1"), "Fazendo", Position.first(),
        wip, false, false, occupancy, Optional.empty(), new Revision(1));
  }
}
