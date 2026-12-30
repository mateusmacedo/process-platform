package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;

class AdmitWaitingOccurrencesTest {

  private static final Instant EARLIER = NOW.minusSeconds(120);
  private static final Instant LATER = NOW.minusSeconds(60);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AtomicInteger born = new AtomicInteger();
  private final AdmitWaitingOccurrences admit = new AdmitWaitingOccurrences(
      purchases.occurrencePorts(),
      () -> new CardId("card-new-" + born.incrementAndGet()), CLOCK,
      (workspace, cause) -> {
      });

  @BeforeEach
  void bound() {
    bind(OccurrenceSamples.binding(2, AutomatedMoveAtCapacity.WAIT));
  }

  private void bind(BoardBindingVersion binding) {
    purchases.bindings.put(WORKSPACE, binding);
  }

  private List<OccurrenceOutcome> admitInDoing() {
    return await(admit.execute(
        AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, DOING)));
  }

  private List<Handling> handlings() {
    return admitInDoing().stream().map(OccurrenceOutcome::handling).toList();
  }

  private static Handling createdAs(int number) {
    return Handling.applied("card created cardId=card-new-" + number);
  }

  private List<String> queued() {
    return purchases.occurrences.queued().stream()
        .map(queued -> queued.waiting().request().occurrence().id()).toList();
  }

  @Test
  void createsTheCardOfTheOldestOccurrenceInTheSlotThatOpened() {
    strict(purchases, DOING, 1, 0);
    OccurrenceSamples.waiting(purchases, "order:2", LATER);
    OccurrenceWait oldest = OccurrenceSamples.waiting(purchases, "order:1",
        EARLIER);

    assertEquals(
        List.of(new OccurrenceOutcome(WORKSPACE, oldest, createdAs(1))),
        admitInDoing());

    Card created = purchases.cards.get(WORKSPACE, new CardId("card-new-1"));
    assertEquals(DOING, created.column());
    assertEquals("run-order:1", created.run().orElseThrow().run().value());
    assertEquals(List.of("order:2"), queued());
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }

  @Test
  void asksForTheRunWithTheCauseAndTheCorrelationOfTheArrival() {
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);

    admitInDoing();

    CommandContext context = purchases.log.contexts().get(0);
    assertTrue(context.idempotencyKey().value()
        .matches("event-start-admission:[0-9a-f]{64}"));
    assertEquals("evt-order:1", context.causationId());
    assertEquals("correlation-1", context.correlationId());
    RunStartRequested asked = (RunStartRequested) purchases.log.facts()
        .stream().filter(RunStartRequested.class::isInstance).findFirst()
        .orElseThrow();
    assertEquals("order:1", asked.occurrenceId());
    assertEquals(OccurrenceSamples.SECRET,
        asked.start().values().get("cliente"));
  }

  @Test
  void createsAsManyCardsAsTheLimitLetsIn() {
    strict(purchases, DOING, 2, 0);
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);
    OccurrenceSamples.waiting(purchases, "order:2", LATER);
    OccurrenceSamples.waiting(purchases, "order:3", NOW);

    assertEquals(List.of(createdAs(1), createdAs(2)), handlings());
    assertEquals(List.of("order:3"), queued());
  }

  @Test
  void stopsAfterTheMostOfAPass() {
    for (int number = 0; number <= OccurrenceAdmission.MOST_PER_PASS; number++) {
      OccurrenceSamples.waiting(purchases, "order:" + number,
          EARLIER.plusSeconds(number));
    }

    assertEquals(OccurrenceAdmission.MOST_PER_PASS, admitInDoing().size());
    assertEquals(1, queued().size());
  }

  @Test
  void doesNothingWithTheColumnFullOrTheQueueEmpty() {
    assertEquals(List.of(), admitInDoing());

    strict(purchases, DOING, 1, 1);
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);

    assertEquals(List.of(), admitInDoing());
    assertEquals(List.of("order:1"), queued());
  }

  @Test
  void letsTheCardThatWaitsForAMilestoneGoFirst() {
    strict(purchases, DOING, 2, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, LATER, "evt-a");
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);

    assertEquals(List.of(), admitInDoing());
    assertEquals(List.of("order:1"), queued());
  }

  @Test
  void followsTheVersionOfTheBindingThatAcceptedTheOccurrence() {
    bind(OccurrenceSamples.binding(3, AutomatedMoveAtCapacity.WAIT));
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);

    assertEquals(List.of(createdAs(1)), handlings());

    Card created = purchases.cards.get(WORKSPACE, new CardId("card-new-1"));
    assertEquals(2, created.run().orElseThrow().bindingVersion());
  }

  @Test
  void refusesTheOccurrenceOfTheBindingThatLeftTheBoardEvenWithoutRoom() {
    strict(purchases, DOING, 1, 1);
    bind(BindingSamples.removed(ID, BindingSamples.REVIEW, 3,
        BindingSamples.byEvent(DOING)));

    assertRefused(OccurrenceRefusal.BINDING_REMOVED);
  }

  @Test
  void refusesTheOccurrenceOfABindingThatIsNotThere() {
    purchases.bindings.clear();

    assertRefused(OccurrenceRefusal.BINDING_REMOVED);
  }

  @Test
  void refusesTheOccurrenceOfTheColumnThatLeftTheBoard() {
    purchases.columns.clear();

    assertRefused(OccurrenceRefusal.COLUMN_REMOVED);
  }

  @Test
  void refusesTheOccurrenceOfTheLockedColumn() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);

    assertRefused(OccurrenceRefusal.COLUMN_LOCKED);
  }

  private void assertRefused(OccurrenceRefusal reason) {
    OccurrenceWait wait = OccurrenceSamples.waiting(purchases, "order:1",
        EARLIER);

    assertEquals(List.of(Handling.refused(reason.code())), handlings());

    assertEquals(
        List.of(new StartOccurrences.Refused(ID, BindingSamples.REVIEW,
            reason, NOW, Optional.of(wait))),
        purchases.occurrences.refused());
    assertTrue(queued().isEmpty());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void takesTheOccurrenceOfTheBoardThatIsGoneOutOfTheQueue() {
    purchases.boards.clear();
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);

    assertEquals(List.of(Handling.ignored("board not found")), handlings());
    assertTrue(queued().isEmpty());
    assertTrue(purchases.occurrences.refused().isEmpty());
  }

  @Test
  void takesTheOccurrenceAlreadyHandledOutOfTheQueueWithoutAnotherCard() {
    OccurrenceWait wait = OccurrenceSamples.waiting(purchases, "order:1",
        EARLIER);
    admitInDoing();
    purchases.occurrences.put(WORKSPACE, wait);

    assertEquals(List.of(Handling.ignored("occurrence already handled")),
        handlings());
    assertTrue(queued().isEmpty());
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }

  @Test
  void findsTheBoardOfTheCardThatOpenedTheSlot() {
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(new CardId("card-1"),
        DOING, 1, Position.first(), "Comprar café"));

    assertEquals(1, await(admit.execute(AdmitCapacityWaits.Command
        .openedBy(WORKSPACE, new CardId("card-1"), DOING))).size());
    assertEquals(List.of(), await(admit.execute(AdmitCapacityWaits.Command
        .openedBy(WORKSPACE, new CardId("card-none"), DOING))));
  }

  @Test
  void givesUpAsAConflictWhenTheColumnKeepsChanging() {
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);
    purchases.occurrences.interfere(() -> purchases.touchColumn(DOING));

    assertFails(BoardError.Code.CONFLICT, admit.execute(
        AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, DOING)));
    assertEquals(List.of("order:1"), queued());
  }

  @Test
  void neverShowsTheValuesOfTheEvent() {
    OccurrenceWait wait = OccurrenceSamples.waiting(purchases, "order:1",
        EARLIER);

    String shown = admitInDoing().toString() + wait;

    assertFalse(shown.contains(OccurrenceSamples.SECRET));
  }
}
