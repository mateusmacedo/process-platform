package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.APPROVED;
import static dev.processplatform.board.core.application.service.CapacitySamples.CHECKED;
import static dev.processplatform.board.core.application.service.CapacitySamples.REVIEWING;
import static dev.processplatform.board.core.application.service.CapacitySamples.TIMEOUT;
import static dev.processplatform.board.core.application.service.CapacitySamples.WAITING;
import static dev.processplatform.board.core.application.service.CapacitySamples.answering;
import static dev.processplatform.board.core.application.service.CapacitySamples.bySystem;
import static dev.processplatform.board.core.application.service.CapacitySamples.request;
import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitEnded;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitJoined;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitRetried;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitStarted;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;
import dev.processplatform.board.core.domain.model.CardFact.WipLimitExceeded;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WipLimit;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;

/** O marco do vínculo que espera a vaga da coluna cheia (ADR 0042). */
class ApplyMilestoneCapacityTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final Instant LONG_AGO = NOW.minus(TIMEOUT.plusHours(1));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ApplyMilestone applyMilestone = new ApplyMilestone(
      purchases.boards, purchases.columns, purchases.cards, purchases.bindings,
      purchases.waits, TIMEOUT, CLOCK);
  private final AdmitCapacityWaits admitCapacityWaits = new AdmitCapacityWaits(
      purchases.boards, purchases.columns, purchases.cards, purchases.waits,
      CLOCK, NoWorkspaceDeleted.check());

  @BeforeEach
  void storeTheRunningContract() {
    purchases.bindings.put(WORKSPACE, WAITING);
    CapacitySamples.running(purchases, "card-1", TODO, 1);
  }

  private Handling apply(String event, String milestone) {
    return await(applyMilestone.execute(new ApplyMilestone.Command(
        ExecutionSamples.delivery(event), new RunId("run-card-1"), CONTRACT,
        milestone)));
  }

  private Handling applyFrom(String event, String correlation,
      String milestone) {
    return await(applyMilestone.execute(new ApplyMilestone.Command(
        new Delivery(WORKSPACE, new IdempotencyKey(event), correlation),
        new RunId("run-card-1"), CONTRACT, milestone)));
  }

  private List<DomainFact> factsAfter(int written) {
    return facts().subList(written, facts().size());
  }

  private Card contract() {
    return purchases.cards.get(WORKSPACE, CONTRACT);
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  /** O cartão com a espera vencida pelo pedido {@code request}, fora da fila. */
  private Card expiredWaitBy(String request) {
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, LONG_AGO,
        request);
    await(purchases.waits.drop(WORKSPACE, ID,
        waiting.capacityWait().orElseThrow()));
    Card expired = CardCapacityWaits.expire(waiting,
        new Authorship(WORKSPACE, Actor.system(), NOW)).state();
    purchases.cards.put(WORKSPACE, expired);
    return expired;
  }

  private static CapacityWait waitFor(String milestone,
      ColumnId column, String event) {
    return new CapacityWait(column, milestone, new RunId("run-card-1"),
        CONTRACT, new IdempotencyKey(event), "correlation-run", NOW,
        NOW.plus(TIMEOUT), CapacityWait.State.WAITING);
  }

  @Test
  void waitsForASlotInTheFullColumnWithoutAnswering() {
    strict(purchases, DOING, 1, 1);

    Handling handling = apply("evt-1", REVIEWING);

    assertEquals(Handling.applied("waiting for a slot in the column"),
        handling);
    assertEquals(TODO, contract().column());
    CapacityWait wait = waitFor(REVIEWING, DOING, "evt-1");
    assertEquals(Optional.of(wait), contract().capacityWait());
    assertEquals(List.of(new CapacityWaitStarted(bySystem("card-1"),
        "run-card-1", REVIEWING, "c-doing", NOW.plus(TIMEOUT).toString())),
        facts());
    assertEquals(List.of(new CapacityWaits.Queued(WORKSPACE, ID, wait)),
        purchases.waits.queued());
  }

  @Test
  void entersTheColumnThatStillHasRoomUnderTheHardLimit() {
    strict(purchases, DOING, 2, 1);

    Handling handling = apply("evt-1", REVIEWING);

    assertEquals(Handling.applied("moved"), handling);
    assertEquals(DOING, contract().column());
    assertTrue(facts().get(0) instanceof CardMoved);
    assertEquals(new MilestoneApplied(
        answering("card-1", "evt-1", "correlation-run"), "run-card-1",
        "card-1", REVIEWING, "applied", "c-doing"), facts().get(1));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void waitsBehindAnOlderWaitEvenWithRoom() {
    strict(purchases, DOING, 2, 1);
    Card older = CapacitySamples.waiting(purchases, "card-0", 2,
        NOW.minusSeconds(60), "evt-0");

    apply("evt-1", REVIEWING);

    assertEquals(TODO, contract().column());
    assertEquals(
        List.of(older.capacityWait().orElseThrow(),
            waitFor(REVIEWING, DOING, "evt-1")),
        purchases.waits.queued().stream()
            .map(CapacityWaits.Queued::capacityWait)
            .toList());
  }

  @Test
  void entersAboveTheSoftLimitEvenWhenTheBindingWaits() {
    purchases.storeColumn(DOING, Optional.of(new WipLimit(1, false)), false,
        false, 1);

    apply("evt-1", REVIEWING);

    assertEquals(DOING, contract().column());
    assertTrue(facts().stream().anyMatch(WipLimitExceeded.class::isInstance));
  }

  @Test
  void ignoresTheRequestTheCardAlreadyWaitsFor() {
    strict(purchases, DOING, 1, 1);
    apply("evt-1", REVIEWING);

    Handling repeated = apply("evt-1", REVIEWING);

    assertEquals(Handling.ignored("already waiting for a slot"), repeated);
    assertEquals(1, facts().size());
    assertEquals(1, purchases.waits.queued().size());
  }

  @Test
  void anotherColumnEndsTheOpenWaitWithTheCauseOfTheOldRequest() {
    strict(purchases, DOING, 1, 1);
    applyFrom("evt-1", "correlation-a", REVIEWING);

    Handling handling = applyFrom("evt-2", "correlation-b", APPROVED);

    assertEquals(Handling.applied("moved"), handling);
    assertEquals(DONE, contract().column());
    assertEquals(Optional.empty(), contract().capacityWait());
    List<DomainFact> answered = factsAfter(1);
    assertTrue(answered.get(0) instanceof CardMoved);
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.SUPERSEDED),
        new MilestoneRefused(answering("card-1", "evt-1", "correlation-a"),
            "run-card-1", "card-1", REVIEWING, "refused", "c-doing",
            "milestone_superseded"),
        new MilestoneApplied(answering("card-1", "evt-2", "correlation-b"),
            "run-card-1", "card-1", APPROVED, "applied", "c-done")),
        answered.subList(1, answered.size()));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void theSameMilestoneFromAnotherBranchJoinsTheOpenWait() {
    strict(purchases, DOING, 1, 1);
    apply("evt-1", REVIEWING);

    Handling handling = apply("evt-2", REVIEWING);

    assertEquals(Handling.applied("joined the wait for a slot"), handling);
    CapacityWait wait = contract().capacityWait().orElseThrow();
    assertEquals(List.of(request(REVIEWING, "evt-1", "correlation-run"),
        request(REVIEWING, "evt-2", "correlation-run")), wait.requests());
    assertEquals(NOW, wait.since());
    assertEquals(List.of(new CapacityWaitJoined(bySystem("card-1"),
        "run-card-1", REVIEWING, "c-doing")), factsAfter(1));
    assertEquals(List.of(new CapacityWaits.Queued(WORKSPACE, ID, wait)),
        purchases.waits.queued());
  }

  @Test
  void anotherMilestoneOfTheSameColumnJoinsTheOpenWait() {
    strict(purchases, DOING, 1, 1);
    apply("evt-1", REVIEWING);

    apply("evt-2", CHECKED);

    CapacityWait wait = contract().capacityWait().orElseThrow();
    assertEquals(List.of(REVIEWING, CHECKED), wait.requests().stream()
        .map(CardMilestones.Request::milestone).toList());
    assertEquals(REVIEWING, wait.milestone());
    assertFalse(facts().stream().anyMatch(MilestoneRefused.class::isInstance));
  }

  @Test
  void ignoresARequestThatAlreadyJoinedTheWait() {
    strict(purchases, DOING, 1, 1);
    apply("evt-1", REVIEWING);
    apply("evt-2", CHECKED);

    Handling repeated = apply("evt-2", CHECKED);

    assertEquals(Handling.ignored("already waiting for a slot"), repeated);
    assertEquals(2, facts().size());
    assertEquals(2, contract().capacityWait().orElseThrow().requests().size());
  }

  @Test
  void anotherColumnRefusesEveryRequestOfTheWaitWithItsOwnCause() {
    strict(purchases, DOING, 1, 1);
    applyFrom("evt-1", "correlation-a", REVIEWING);
    applyFrom("evt-2", "correlation-b", CHECKED);

    applyFrom("evt-3", "correlation-c", APPROVED);

    List<DomainFact> answered = factsAfter(2);
    assertTrue(answered.get(0) instanceof CardMoved);
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.SUPERSEDED),
        new MilestoneRefused(answering("card-1", "evt-1", "correlation-a"),
            "run-card-1", "card-1", REVIEWING, "refused", "c-doing",
            "milestone_superseded"),
        new MilestoneRefused(answering("card-1", "evt-2", "correlation-b"),
            "run-card-1", "card-1", CHECKED, "refused", "c-doing",
            "milestone_superseded"),
        new MilestoneApplied(answering("card-1", "evt-3", "correlation-c"),
            "run-card-1", "card-1", APPROVED, "applied", "c-done")),
        answered.subList(1, answered.size()));
  }

  @Test
  void theCardAlreadyInTheColumnAnswersEveryRequestOfTheWaitAndTheNewOne() {
    strict(purchases, DOING, 1, 1);
    applyFrom("evt-1", "correlation-a", REVIEWING);
    purchases.cards.put(WORKSPACE, movedTo(contract(), DOING));

    Handling handling = applyFrom("evt-2", "correlation-b", CHECKED);

    assertEquals(Handling.applied("already in the column"), handling);
    assertEquals(Optional.empty(), contract().capacityWait());
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.ADMITTED),
        new MilestoneApplied(answering("card-1", "evt-1", "correlation-a"),
            "run-card-1", "card-1", REVIEWING, "applied", "c-doing"),
        new MilestoneApplied(answering("card-1", "evt-2", "correlation-b"),
            "run-card-1", "card-1", CHECKED, "applied", "c-doing")),
        factsAfter(1));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void anotherColumnAnswersAppliedTheWaitOfTheColumnTheCardIsIn() {
    strict(purchases, DOING, 1, 1);
    applyFrom("evt-1", "correlation-a", REVIEWING);
    purchases.cards.put(WORKSPACE, movedTo(contract(), DOING));

    applyFrom("evt-2", "correlation-b", APPROVED);

    assertEquals(DONE, contract().column());
    List<DomainFact> answered = factsAfter(1);
    assertTrue(answered.get(0) instanceof CardMoved);
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.ADMITTED),
        new MilestoneApplied(answering("card-1", "evt-1", "correlation-a"),
            "run-card-1", "card-1", REVIEWING, "applied", "c-doing"),
        new MilestoneApplied(answering("card-1", "evt-2", "correlation-b"),
            "run-card-1", "card-1", APPROVED, "applied", "c-done")),
        answered.subList(1, answered.size()));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void aRequestOfTheRunForTheColumnOfAnExpiredWaitPutsItBackInTheQueue() {
    strict(purchases, DOING, 1, 1);
    expiredWaitBy("evt-a");

    Handling handling = apply("evt-2", REVIEWING);

    assertEquals(Handling.applied("requeued the expired wait for a slot"),
        handling);
    CapacityWait wait = contract().capacityWait().orElseThrow();
    assertEquals(CapacityWait.State.WAITING, wait.state());
    assertEquals(NOW, wait.since());
    assertEquals(NOW.plus(TIMEOUT), wait.deadline());
    assertEquals(List.of(request(REVIEWING, "evt-a", "correlation-card-1"),
        request(REVIEWING, "evt-2", "correlation-run")), wait.requests());
    assertEquals(TODO, contract().column());
    assertEquals(List.of(new CapacityWaits.Queued(WORKSPACE, ID, wait)),
        purchases.waits.queued());
    assertEquals(List.of(
        new CapacityWaitRetried(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", NOW.plus(TIMEOUT).toString()),
        new CapacityWaitJoined(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing")),
        facts());
  }

  @Test
  void admitsTheRequeuedWaitWhenASlotOpensAndAnswersTheNewRequest() {
    strict(purchases, DOING, 1, 1);
    expiredWaitBy("evt-a");
    apply("evt-2", REVIEWING);
    strict(purchases, DOING, 1, 0);

    Handling admitted = await(admitCapacityWaits.execute(
        AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, DOING)));

    assertEquals(Handling.applied("admitted=1 settled=0 dropped=0"),
        admitted);
    assertEquals(DOING, contract().column());
    assertEquals(Optional.empty(), contract().capacityWait());
    assertTrue(purchases.waits.queued().isEmpty());
    List<DomainFact> answered = factsAfter(2);
    assertTrue(answered.get(0) instanceof CardMoved);
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.ADMITTED),
        new MilestoneApplied(
            answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
            "card-1", REVIEWING, "applied", "c-doing"),
        new MilestoneApplied(answering("card-1", "evt-2", "correlation-run"),
            "run-card-1", "card-1", REVIEWING, "applied", "c-doing")),
        answered.subList(1, answered.size()));
  }

  @Test
  void ignoresTheRepeatedRequestThatPutTheExpiredWaitBackInTheQueue() {
    strict(purchases, DOING, 1, 1);
    expiredWaitBy("evt-a");
    apply("evt-2", REVIEWING);

    Handling repeated = apply("evt-2", REVIEWING);

    assertEquals(Handling.ignored("already waiting for a slot"), repeated);
    assertEquals(2, facts().size());
    assertEquals(2, contract().capacityWait().orElseThrow().requests().size());
    assertEquals(1, purchases.waits.queued().size());
  }

  @Test
  void aRequestForTheColumnOfAnExpiredWaitOfAnotherRunOnlyJoinsIt() {
    strict(purchases, DOING, 1, 1);
    CapacityWait other = new CapacityWait(DOING, REVIEWING,
        new RunId("run-other"), CONTRACT, new IdempotencyKey("evt-a"),
        "correlation-other", LONG_AGO, NOW.minusSeconds(3600),
        CapacityWait.State.EXPIRED);
    purchases.cards.put(WORKSPACE, withWait(contract(), other));

    Handling handling = apply("evt-2", REVIEWING);

    assertEquals(Handling.applied("joined the wait for a slot"), handling);
    CapacityWait wait = contract().capacityWait().orElseThrow();
    assertTrue(wait.isExpired());
    assertEquals(LONG_AGO, wait.since());
    assertEquals(2, wait.requests().size());
    assertEquals(List.of(new CapacityWaitJoined(bySystem("card-1"),
        "run-other", REVIEWING, "c-doing")), facts());
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void anotherMilestoneInAFullColumnReplacesTheWait() {
    strict(purchases, DOING, 1, 1);
    strict(purchases, DONE, 1, 1);
    apply("evt-1", REVIEWING);

    apply("evt-2", APPROVED);

    assertEquals(TODO, contract().column());
    CapacityWait replaced = waitFor(APPROVED, DONE, "evt-2");
    assertEquals(Optional.of(replaced), contract().capacityWait());
    assertEquals(List.of(new CapacityWaits.Queued(WORKSPACE, ID, replaced)),
        purchases.waits.queued());
    assertTrue(facts().get(facts().size() - 1) instanceof CapacityWaitStarted);
  }

  @Test
  void answersTheCardAlreadyInTheColumnAndEndsTheWaitOfAnotherMilestone() {
    strict(purchases, DONE, 1, 1);
    apply("evt-1", APPROVED);
    purchases.cards.put(WORKSPACE, movedTo(contract(), DOING));

    Handling handling = apply("evt-2", REVIEWING);

    assertEquals(Handling.applied("already in the column"), handling);
    assertEquals(Optional.empty(), contract().capacityWait());
    assertTrue(factsAfter(1).contains(new MilestoneRefused(
        answering("card-1", "evt-1", "correlation-run"), "run-card-1",
        "card-1", APPROVED, "refused", "c-done", "milestone_superseded")));
    assertEquals(new MilestoneApplied(
        answering("card-1", "evt-2", "correlation-run"), "run-card-1",
        "card-1", REVIEWING, "applied", "c-doing"),
        facts().get(facts().size() - 1));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  private static Card movedTo(Card card, ColumnId column) {
    return rebuilt(card, column, card.capacityWait());
  }

  private static Card withWait(Card card, CapacityWait wait) {
    return rebuilt(card, card.column(), Optional.of(wait));
  }

  private static Card rebuilt(Card card, ColumnId column,
      Optional<CapacityWait> wait) {
    return new Card(card.id(), card.board(), column, card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(), card.attachments(), card.archival(), card.revision(),
        card.run(), card.delegation(), wait);
  }

  @Test
  void refusesTheLockedFullColumnInsteadOfWaiting() {
    purchases.storeColumn(DOING, Optional.of(new WipLimit(1, true)), false,
        true, 1);

    assertEquals(Handling.refused("column_locked"),
        apply("evt-1", REVIEWING));
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void refusesWhenTheColumnOfTheCardIsLocked() {
    strict(purchases, DOING, 1, 1);
    purchases.storeColumn(TODO, Optional.empty(), false, true, 1);

    assertEquals(Handling.refused("column_locked"),
        apply("evt-1", REVIEWING));
  }

  @Test
  void waitsWhenTheColumnFillsBetweenTheReadAndTheMove() {
    strict(purchases, DOING, 1, 0);
    purchases.waits.interfereWithReads(
        CapacitySamples.occupiedOnce(purchases, DOING, 1));

    Handling handling = apply("evt-1", REVIEWING);

    assertEquals(Handling.applied("waiting for a slot in the column"),
        handling);
    assertEquals(TODO, contract().column());
  }

  @Test
  void readsAgainWhenTheColumnChangesBeforeTheWaitIsSaved() {
    strict(purchases, DOING, 1, 1);
    purchases.waits
        .interfere(CapacitySamples.occupiedOnce(purchases, DOING, 1));

    apply("evt-1", REVIEWING);

    assertEquals(2, purchases.waits.writes());
    assertEquals(1, purchases.waits.queued().size());
  }
}
