package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.CHECKED;
import static dev.processplatform.board.core.application.service.CapacitySamples.REVIEWING;
import static dev.processplatform.board.core.application.service.CapacitySamples.answering;
import static dev.processplatform.board.core.application.service.CapacitySamples.bySystem;
import static dev.processplatform.board.core.application.service.CapacitySamples.request;
import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitEnded;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;

/**
 * A vaga que abre admite as esperas da coluna, a mais antiga primeiro, uma
 * por vaga (ADR 0042).
 */
class AdmitCapacityWaitsTest {

  private static final Instant EARLIER = NOW.minusSeconds(120);
  private static final Instant LATER = NOW.minusSeconds(60);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AdmitCapacityWaits admitCapacityWaits = new AdmitCapacityWaits(
      purchases.boards, purchases.columns, purchases.cards, purchases.waits,
      CLOCK, NoWorkspaceDeleted.check());

  private Handling admitInDoing() {
    return await(admitCapacityWaits.execute(
        AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, DOING)));
  }

  private Card card(String id) {
    return purchases.cards.get(WORKSPACE, new CardId(id));
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  private List<String> queuedCards() {
    return purchases.waits.queued().stream()
        .map(queued -> queued.capacityWait().card().value()).toList();
  }

  private void twoWaitsForOneSlot() {
    strict(purchases, DOING, 1, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, EARLIER, "evt-a");
    CapacitySamples.waiting(purchases, "card-2", 2, LATER, "evt-b");
  }

  @Test
  void admitsTheOldestWaitIntoTheSlotThatOpened() {
    twoWaitsForOneSlot();

    Handling handling = admitInDoing();

    assertEquals(Handling.applied("admitted=1 settled=0 dropped=0"),
        handling);
    assertEquals(DOING, card("card-1").column());
    assertEquals(Optional.empty(), card("card-1").capacityWait());
    assertTrue(facts().get(0) instanceof CardMoved);
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.ADMITTED),
        new MilestoneApplied(
            answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
            "card-1", REVIEWING, "applied", "c-doing")),
        facts().subList(1, 3));
  }

  @Test
  void answersUnderAKeyOfItsOwnWithTheRequestAsTheCause() {
    twoWaitsForOneSlot();

    admitInDoing();

    CommandContext context = purchases.log.contexts().get(0);
    assertEquals(new IdempotencyKey(
        "capacity-admission:card-1:" + EARLIER.toEpochMilli()),
        context.idempotencyKey());
    assertEquals("evt-a", context.causationId());
    assertEquals("correlation-card-1", context.correlationId());
    assertTrue(context.actor().isSystem());
  }

  @Test
  void keepsTheNewerWaitWhenTheLastSlotIsTaken() {
    twoWaitsForOneSlot();

    admitInDoing();

    assertEquals(TODO, card("card-2").column());
    assertEquals(List.of("card-2"), queuedCards());
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }

  @Test
  void aRepeatedOpeningDoesNotMoveTheCardTwice() {
    strict(purchases, DOING, 3, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, EARLIER, "evt-a");
    CapacitySamples.waiting(purchases, "card-2", 2, LATER, "evt-b");
    boolean[] repeated = {false};
    purchases.waits.interfere(() -> {
      if (!repeated[0]) {
        repeated[0] = true;
        admitInDoing();
      }
    });

    Handling late = admitInDoing();

    assertEquals(Handling.ignored("no wait to admit"), late);
    assertEquals(1, factsOf(MilestoneApplied.class, "card-1"));
    assertEquals(1, factsOf(CardMoved.class, "card-1"));
    assertEquals(2, purchases.columns.get(WORKSPACE, DOING).occupancy());
    assertTrue(queuedCards().isEmpty());
  }

  private long factsOf(Class<? extends DomainFact> type, String card) {
    return facts().stream().filter(type::isInstance)
        .filter(fact -> fact.occurrence().aggregateId().equals(card))
        .count();
  }

  @Test
  void admitsAsManyWaitsAsTheLimitLetsIn() {
    twoWaitsForOneSlot();
    purchases.storeColumn(DOING, Optional.empty(), false, false, 0);

    assertEquals(Handling.applied("admitted=2 settled=0 dropped=0"),
        admitInDoing());
    assertTrue(queuedCards().isEmpty());
  }

  @Test
  void stopsAfterTheMostWaitsOfOnePass() {
    for (int number = 1; number <= CapacityAdmission.MOST_PER_PASS
        + 1; number++) {
      CapacitySamples.waiting(purchases, "card-" + number, number,
          EARLIER.plusSeconds(number), "evt-" + number);
    }

    admitInDoing();

    assertEquals(1, queuedCards().size());
  }

  @Test
  void refusesTheWaitsOfAColumnTheBoardNoLongerHas() {
    ColumnId gone = new ColumnId("c-gone");
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    CapacityWait toGone = new CapacityWait(gone, REVIEWING,
        new RunId("run-card-1"), waiting.id(), new IdempotencyKey("evt-a"),
        "correlation-card-1", EARLIER, EARLIER.plusSeconds(60),
        CapacityWait.State.WAITING);
    replaceWait(waiting, toGone);

    Handling handling = await(admitCapacityWaits
        .execute(AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, gone)));

    assertEquals(Handling.applied("admitted=0 settled=1 dropped=0"),
        handling);
    assertEquals(new MilestoneRefused(
        answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
        "card-1", REVIEWING, "refused", "c-gone", "column_removed"),
        facts().get(1));
    assertTrue(queuedCards().isEmpty());
  }

  private void replaceWait(Card card, CapacityWait wait) {
    CapacityWait previous = card.capacityWait().orElseThrow();
    await(purchases.waits.drop(WORKSPACE, ID, previous));
    purchases.cards.put(WORKSPACE, withWait(card, Optional.of(wait),
        card.archival(), card.run()));
    purchases.waits.put(WORKSPACE, ID, wait);
  }

  private static Card withWait(Card card, Optional<CapacityWait> wait,
      Optional<Archival> archival,
      Optional<RunReservation> run) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(), card.attachments(), archival, card.revision(), run,
        card.delegation(), wait);
  }

  @Test
  void refusesTheWaitOfAnArchivedCard() {
    strict(purchases, DOING, 1, 0);
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    purchases.cards.put(WORKSPACE, withWait(waiting, waiting.capacityWait(),
        Optional.of(new Archival(NOW, waiting.id())), waiting.run()));

    admitInDoing();

    assertEquals(new MilestoneRefused(
        answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
        "card-1", REVIEWING, "refused", "c-doing", "card_archived"),
        facts().get(1));
  }

  @Test
  void endsWithoutAnswerTheWaitOfARunThatNoLongerHoldsTheCard() {
    strict(purchases, DOING, 1, 0);
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    purchases.cards.put(WORKSPACE, withWait(waiting, waiting.capacityWait(),
        waiting.archival(), Optional.empty()));

    admitInDoing();

    assertEquals(List.of(new CapacityWaitEnded(bySystem("card-1"),
        "run-card-1", REVIEWING, "c-doing", CardCapacityWaits.RUN_CLOSED)),
        facts());
  }

  @Test
  void answersAppliedForTheCardAlreadyInTheFullColumn() {
    strict(purchases, DOING, 1, 1);
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    purchases.cards.put(WORKSPACE, inDoing(waiting));

    Handling handling = admitInDoing();

    assertEquals(Handling.applied("admitted=1 settled=0 dropped=0"),
        handling);
    assertEquals(new MilestoneApplied(
        answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
        "card-1", REVIEWING, "applied", "c-doing"), facts().get(1));
    assertEquals(Optional.empty(), card("card-1").capacityWait());
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
    assertTrue(queuedCards().isEmpty());
  }

  @Test
  void settlesTheWaitOfTheMovedCardThatIsBehindOthers() {
    strict(purchases, DOING, 1, 1);
    CapacitySamples.waiting(purchases, "card-0", 1, EARLIER, "evt-0");
    Card behind = CapacitySamples.waiting(purchases, "card-1", 2, LATER,
        "evt-a");
    purchases.cards.put(WORKSPACE, inDoing(behind));

    Handling handling = await(admitCapacityWaits
        .execute(AdmitCapacityWaits.Command.openedBy(WORKSPACE,
            new CardId("card-1"), TODO)));

    assertEquals(Handling.applied("admitted=1 settled=0 dropped=0"),
        handling);
    assertEquals(Optional.empty(), card("card-1").capacityWait());
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.ADMITTED),
        new MilestoneApplied(
            answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
            "card-1", REVIEWING, "applied", "c-doing")),
        facts());
    assertEquals(List.of("card-0"), queuedCards());
  }

  @Test
  void leavesTheWaitOfAnArchivedCardInTheColumnToTheAdmission() {
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    purchases.cards.put(WORKSPACE, withWait(inDoing(waiting),
        waiting.capacityWait(), Optional.of(new Archival(NOW, waiting.id())),
        waiting.run()));

    assertEquals(Handling.ignored("no wait to admit"), openedByCardOne());
    assertTrue(card("card-1").capacityWait().isPresent());
  }

  @Test
  void leavesTheWaitOfARunThatNoLongerHoldsTheCardToTheAdmission() {
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    purchases.cards.put(WORKSPACE, withWait(inDoing(waiting),
        waiting.capacityWait(), waiting.archival(), Optional.empty()));

    assertEquals(Handling.ignored("no wait to admit"), openedByCardOne());
    assertTrue(card("card-1").capacityWait().isPresent());
  }

  private Handling openedByCardOne() {
    return await(admitCapacityWaits.execute(AdmitCapacityWaits.Command
        .openedBy(WORKSPACE, new CardId("card-1"), TODO)));
  }

  @Test
  void answersEveryRequestOfTheAdmittedWaitWithItsOwnCause() {
    strict(purchases, DOING, 1, 0);
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, EARLIER,
        "evt-a");
    purchases.cards.put(WORKSPACE, CardCapacityWaits.join(waiting,
        request(CHECKED, "evt-a2", "correlation-other"),
        new Authorship(WORKSPACE, Actor.system(), LATER)).state());

    admitInDoing();

    assertEquals(DOING, card("card-1").column());
    assertEquals(List.of(
        new CapacityWaitEnded(bySystem("card-1"), "run-card-1", REVIEWING,
            "c-doing", CardCapacityWaits.ADMITTED),
        new MilestoneApplied(
            answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
            "card-1", REVIEWING, "applied", "c-doing"),
        new MilestoneApplied(
            answering("card-1", "evt-a2", "correlation-other"), "run-card-1",
            "card-1", CHECKED, "applied", "c-doing")),
        facts().subList(1, 4));
    assertTrue(queuedCards().isEmpty());
  }

  private static Card inDoing(Card card) {
    return new Card(card.id(), card.board(), DOING, card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(), card.attachments(), card.archival(), card.revision(),
        card.run(), card.delegation(), card.capacityWait());
  }

  @Test
  void dropsTheQueueItemTheCardNoLongerHasAndAdmitsTheNext() {
    twoWaitsForOneSlot();
    Card first = card("card-1");
    purchases.cards.put(WORKSPACE, withWait(first, Optional.empty(),
        first.archival(), first.run()));

    Handling handling = admitInDoing();

    assertEquals(Handling.applied("admitted=1 settled=0 dropped=1"),
        handling);
    assertEquals(DOING, card("card-2").column());
    assertEquals(1, purchases.waits.drops());
  }

  @Test
  void refusesTheWaitsOfALockedColumn() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, EARLIER, "evt-a");

    admitInDoing();

    assertEquals(new MilestoneRefused(
        answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
        "card-1", REVIEWING, "refused", "c-doing", "column_locked"),
        facts().get(1));
    assertTrue(queuedCards().isEmpty());
  }

  @Test
  void stopsWhenTheColumnFillsBeforeTheMove() {
    twoWaitsForOneSlot();
    purchases.cards.interfereWithFinds(
        CapacitySamples.occupiedOnce(purchases, DOING, 1));

    assertEquals(Handling.ignored("no wait to admit"), admitInDoing());
    assertEquals(List.of("card-1", "card-2"), queuedCards());
  }

  @Test
  void leavesTheFullColumnAlone() {
    strict(purchases, DOING, 1, 1);
    CapacitySamples.waiting(purchases, "card-1", 1, EARLIER, "evt-a");

    assertEquals(Handling.ignored("no wait to admit"), admitInDoing());
  }

  @Test
  void findsTheBoardThroughTheCardOfTheFact() {
    twoWaitsForOneSlot();

    Handling handling = await(admitCapacityWaits
        .execute(AdmitCapacityWaits.Command.openedBy(WORKSPACE,
            new CardId("card-2"), DOING)));

    assertEquals(Handling.Kind.APPLIED, handling.kind());
  }

  @Test
  void ignoresTheFactOfACardThatNoLongerExists() {
    assertEquals(Handling.ignored("card not found"),
        await(admitCapacityWaits
            .execute(AdmitCapacityWaits.Command.openedBy(WORKSPACE,
                new CardId("card-9"), DOING))));
  }

  @Test
  void ignoresTheBoardThatNoLongerExists() {
    twoWaitsForOneSlot();
    purchases.boards.clear();

    assertEquals(Handling.ignored("board not found"), admitInDoing());
  }

  @Test
  void readsTheQueueBeforeTheBoard() {
    purchases.boards.clear();

    assertEquals(Handling.ignored("no wait to admit"), admitInDoing());
  }

  @Test
  void readsOnlyTheCardAndTheEmptyQueueForTheFactOfACard() {
    CapacitySamples.running(purchases, "card-5", DOING, 1);
    purchases.boards.clear();

    Handling handling = await(admitCapacityWaits
        .execute(AdmitCapacityWaits.Command.openedBy(WORKSPACE,
            new CardId("card-5"), TODO)));

    assertEquals(Handling.ignored("no wait to admit"), handling);
  }

  @Test
  void takesTheBoardOrTheCardButNotBoth() {
    Optional<BoardId> board = Optional.of(new BoardId("b-1"));
    Optional<CardId> card = Optional.of(new CardId("c-1"));
    assertThrows(IllegalArgumentException.class,
        () -> new AdmitCapacityWaits.Command(WORKSPACE, DOING, board, card));
    assertThrows(IllegalArgumentException.class,
        () -> new AdmitCapacityWaits.Command(WORKSPACE, DOING,
            Optional.empty(), Optional.empty()));
  }

  @Test
  void listsTheWaitsWithTheWorkspaceAndTheBoard() {
    twoWaitsForOneSlot();

    List<CapacityWaits.Queued> all = await(purchases.waits.all());

    assertEquals(2, all.size());
    assertEquals(ID, all.get(0).board());
  }
}
