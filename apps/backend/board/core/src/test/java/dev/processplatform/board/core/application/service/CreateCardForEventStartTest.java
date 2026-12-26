package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.occupiedOnce;
import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.OccurrenceSamples.command;
import static dev.processplatform.board.core.application.service.OccurrenceSamples.request;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardFact.WipLimitExceeded;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.RunTrigger;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;

class CreateCardForEventStartTest {

  private static final Handling REPEATED = Handling
      .ignored("occurrence already handled");
  private static final Handling WAITING = Handling
      .applied("waiting for a slot");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AtomicInteger born = new AtomicInteger();
  private final CreateCardForEventStart createCard = new CreateCardForEventStart(
      purchases.occurrencePorts(),
      () -> new CardId("card-new-" + born.incrementAndGet()), CLOCK);

  @BeforeEach
  void bound() {
    bind(OccurrenceSamples.binding(2, AutomatedMoveAtCapacity.EXCEED));
  }

  private void bind(BoardBindingVersion binding) {
    purchases.bindings.put(WORKSPACE, binding);
  }

  private void waitingAtCapacity() {
    bind(OccurrenceSamples.binding(2, AutomatedMoveAtCapacity.WAIT));
  }

  private Handling handled(String occurrence, String eventId) {
    return await(createCard.execute(command(request(occurrence), eventId)));
  }

  private Card card(int number) {
    return purchases.cards.get(WORKSPACE, new CardId("card-new-" + number));
  }

  private <T extends DomainFact> List<T> factsOf(Class<T> type) {
    return purchases.log.facts().stream().filter(type::isInstance)
        .map(type::cast).toList();
  }

  private static Handling createdAs(int number) {
    return Handling.applied("card created cardId=card-new-" + number);
  }

  @Test
  void createsTheCardInTheColumnOfTheBindingWithTheRunOfTheMessage() {
    assertEquals(createdAs(1), handled("order:1", "evt-1"));

    Card created = card(1);
    assertEquals(DOING, created.column());
    assertEquals(OccurrenceSamples.TITLE, created.title());
    assertEquals(Optional.empty(), created.type());
    RunReservation run = created.run().orElseThrow();
    assertEquals("run-order:1", run.run().value());
    assertEquals(RunTrigger.EVENT, run.trigger());
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }

  @Test
  void asksForTheRunAtTheStartOfTheEventWithItsValuesAndTheOccurrence() {
    handled("order:1", "evt-1");

    RunStartRequested asked = factsOf(RunStartRequested.class).get(0);
    assertEquals("event", asked.trigger());
    assertEquals("order:1", asked.occurrenceId());
    assertEquals("order", asked.start().nodeId());
    assertEquals("message", asked.start().kind());
    assertEquals("def-order", asked.start().definitionId());
    assertEquals(Map.of("cliente", OccurrenceSamples.SECRET),
        asked.start().values());
  }

  @Test
  void writesAsTheSystemUnderTheKeyOfTheOccurrenceWithTheMessageAsTheCause() {
    handled("order:1", "evt-1");

    CommandContext context = purchases.log.contexts().get(0);
    assertTrue(context.actor().isSystem());
    assertTrue(context.idempotencyKey().value()
        .matches("event-start:[0-9a-f]{64}"));
    assertEquals("evt-1", context.causationId());
    assertEquals("correlation-1", context.correlationId());
    assertEquals(ChainLink.person(), context.chain());
  }

  @Test
  void keepsTheDepthOfTheChainWithAndWithoutAnAutomation() {
    await(createCard.execute(new CreateCardForEventStart.Command(
        OccurrenceSamples.delivery("evt-1"), request("order:1"), 2,
        Optional.of("auto-1"))));
    await(createCard.execute(new CreateCardForEventStart.Command(
        OccurrenceSamples.delivery("evt-2"), request("order:2"), 2,
        Optional.empty())));

    List<CommandContext> contexts = purchases.log.contexts();
    assertEquals(new ChainLink(2, "auto-1", null, "evt-1"),
        contexts.get(0).chain());
    assertEquals(new ChainLink(2, null, null, "evt-2"),
        contexts.get(1).chain());
  }

  @Test
  void createsTheCardOfAnOccurrenceOnceEvenInAnotherMessage() {
    handled("order:1", "evt-1");

    assertEquals(REPEATED, handled("order:1", "evt-1"));
    assertEquals(REPEATED, handled("order:1", "evt-2"));

    assertNull(card(2));
    assertNull(card(3));
    assertEquals(1, factsOf(RunStartRequested.class).size());
  }

  @Test
  void createsACardForEachOccurrence() {
    handled("order:1", "evt-1");

    assertEquals(createdAs(2), handled("order:2", "evt-2"));
    assertEquals(2, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }

  @Test
  void goesOverTheStrictLimitWhenTheBindingAllowsIt() {
    strict(purchases, DOING, 1, 1);

    assertEquals(createdAs(1), handled("order:1", "evt-1"));

    WipLimitExceeded exceeded = factsOf(WipLimitExceeded.class).get(0);
    assertEquals(DOING.value(), exceeded.columnId());
    assertEquals(2, exceeded.occupancy());
    assertEquals(1, exceeded.limit());
  }

  @Test
  void holdsTheOccurrenceInTheQueueOfTheFullColumn() {
    waitingAtCapacity();
    strict(purchases, DOING, 1, 1);

    assertEquals(WAITING, handled("order:1", "evt-1"));

    assertNull(card(1));
    assertTrue(purchases.log.facts().isEmpty());
    OccurrenceWait held = purchases.occurrences.queued().get(0).waiting();
    assertEquals(request("order:1"), held.request());
    assertEquals(DOING, held.column());
    assertEquals(NOW, held.since());
    assertEquals("evt-1", held.cause().causationId());
    assertEquals("correlation-1", held.cause().correlationId());
  }

  @Test
  void holdsTheSameOccurrenceOnce() {
    waitingAtCapacity();
    strict(purchases, DOING, 1, 1);
    handled("order:1", "evt-1");

    assertEquals(REPEATED, handled("order:1", "evt-2"));
    assertEquals(1, purchases.occurrences.queued().size());
  }

  @Test
  void createsTheCardWhenTheColumnThatMakesItWaitHasRoom() {
    waitingAtCapacity();
    strict(purchases, DOING, 1, 0);

    assertEquals(createdAs(1), handled("order:1", "evt-1"));
    assertTrue(purchases.occurrences.queued().isEmpty());
  }

  @Test
  void createsTheCardWhenTheColumnHasNoStrictLimit() {
    waitingAtCapacity();
    OccurrenceSamples.waiting(purchases, "order:0", NOW.minusSeconds(60));

    assertEquals(createdAs(1), handled("order:1", "evt-1"));
  }

  @Test
  void waitsBehindTheOccurrenceAlreadyInTheQueue() {
    waitingAtCapacity();
    strict(purchases, DOING, 2, 1);
    OccurrenceSamples.waiting(purchases, "order:0", NOW.minusSeconds(60));

    assertEquals(WAITING, handled("order:1", "evt-1"));
    assertEquals(2, purchases.occurrences.queued().size());
  }

  @Test
  void waitsBehindTheCardThatWaitsForTheSameColumn() {
    waitingAtCapacity();
    strict(purchases, DOING, 2, 1);
    CapacitySamples.waiting(purchases, "card-1", 1, NOW.minusSeconds(60),
        "evt-a");

    assertEquals(WAITING, handled("order:1", "evt-1"));
  }

  @Test
  void readsAgainWhenTheColumnChangesBeforeTheWaitIsWritten() {
    waitingAtCapacity();
    strict(purchases, DOING, 1, 1);
    purchases.occurrences.interfere(occupiedOnce(purchases, DOING, 0));

    assertEquals(createdAs(1), handled("order:1", "evt-1"));
    assertTrue(purchases.occurrences.queued().isEmpty());
  }

  @Test
  void givesUpAsAConflictWhenTheColumnKeepsChanging() {
    purchases.occurrences.interfere(() -> purchases.touchColumn(DOING));

    assertFails(BoardError.Code.CONFLICT,
        createCard.execute(command(request("order:1"), "evt-1")));
    assertEquals(1, purchases.cards.disputes().size());
  }

  @Test
  void refusesWithoutCountingWhenTheBindingWasNeverThere() {
    purchases.bindings.clear();

    assertEquals(Handling.refused("binding_not_found"),
        handled("order:1", "evt-1"));
    assertTrue(purchases.occurrences.refused().isEmpty());
  }

  @Test
  void refusesWithoutCountingWhenTheBoardIsGone() {
    purchases.boards.clear();

    assertEquals(Handling.refused("binding_not_found"),
        handled("order:1", "evt-1"));
    assertTrue(purchases.occurrences.refused().isEmpty());
  }

  @Test
  void countsTheRefusalOfTheRemovedBinding() {
    bind(BindingSamples.removed(ID, BindingSamples.REVIEW, 2,
        BindingSamples.byEvent(DOING)));

    assertRefused(OccurrenceRefusal.BINDING_REMOVED, request("order:1"));
  }

  @Test
  void countsTheRefusalOfAReplacedVersion() {
    assertRefused(OccurrenceRefusal.BINDING_VERSION_REPLACED,
        request("order:1", 1, "order"));
  }

  @Test
  void countsTheRefusalOfAStartTheBindingDoesNotWaitFor() {
    assertRefused(OccurrenceRefusal.START_NOT_IN_BINDING,
        request("order:1", 2, "another"));
  }

  @Test
  void countsTheRefusalOfTheColumnThatLeftTheBoard() {
    purchases.columns.clear();

    assertRefused(OccurrenceRefusal.COLUMN_REMOVED, request("order:1"));
  }

  @Test
  void countsTheRefusalOfTheLockedColumn() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);

    assertRefused(OccurrenceRefusal.COLUMN_LOCKED, request("order:1"));
  }

  private void assertRefused(OccurrenceRefusal reason,
      EventStartRequest request) {
    Handling handling = await(createCard.execute(command(request, "evt-1")));

    assertEquals(Handling.refused(reason.code()), handling);
    assertEquals(
        List.of(new StartOccurrences.Refused(ID, BindingSamples.REVIEW,
            reason, NOW, Optional.empty())),
        purchases.occurrences.refused());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void countsTheRefusalOfTheChainBeyondTheLimitAndAcceptsTheLastLink() {
    Optional<String> automation = Optional.of("auto-1");
    assertEquals(createdAs(1), chained("order:1", 5, automation));

    assertEquals(Handling.refused("automation_chain_limit"),
        chained("order:2", 6, automation));
    assertEquals(OccurrenceRefusal.CHAIN_LIMIT,
        purchases.occurrences.refused().get(0).reason());
  }

  @Test
  void refusesTheChainOfProcessesBeyondTheLimitWithoutAnAutomation() {
    assertEquals(createdAs(1), chained("order:1", 5, Optional.empty()));
    assertEquals(Handling.refused("automation_chain_limit"),
        chained("order:2", 6, Optional.empty()));
  }

  private Handling chained(String occurrence, int depth,
      Optional<String> automation) {
    return await(createCard.execute(new CreateCardForEventStart.Command(
        OccurrenceSamples.delivery("evt-" + occurrence), request(occurrence),
        depth, automation)));
  }

  @Test
  void countsTheRefusalOfAnOccurrenceOnce() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);
    handled("order:1", "evt-1");

    assertEquals(REPEATED, handled("order:1", "evt-2"));
    assertEquals(1, purchases.occurrences.refused().size());
  }

  @Test
  void bornInAColumnThatTriggersAnotherBindingStartsOnlyTheRunOfTheEvent() {
    bind(BindingSamples.version(ID, new BindingKey("by-column"), 1,
        BindingSamples.terms(DOING)));

    handled("order:1", "evt-1");

    assertEquals(1, factsOf(RunStartRequested.class).size());
  }

  @Test
  void neverShowsTheValuesOfTheEvent() {
    Handling created = handled("order:1", "evt-1");
    purchases.storeColumn(TODO, Optional.empty(), false, true, 0);
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);
    Handling refused = handled("order:2", "evt-2");

    String shown = created.toString() + refused
        + purchases.occurrences.refused() + card(1)
        + command(request("order:3"), "evt-3") + purchases.log.facts();
    assertFalse(shown.contains(OccurrenceSamples.SECRET));
  }
}
