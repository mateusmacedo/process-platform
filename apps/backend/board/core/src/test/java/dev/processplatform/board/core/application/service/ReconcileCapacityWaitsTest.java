package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.REVIEWING;
import static dev.processplatform.board.core.application.service.CapacitySamples.answering;
import static dev.processplatform.board.core.application.service.CapacitySamples.bySystem;
import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitExpired;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * O reconciliador recupera o aviso de vaga perdido e vence a espera de prazo
 * passado (ADR 0042).
 */
class ReconcileCapacityWaitsTest {

  private static final Instant LONG_AGO = NOW.minus(Duration.ofHours(25));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ReconcileCapacityWaits reconcile = new ReconcileCapacityWaits(
      purchases.boards, purchases.columns, purchases.cards, purchases.waits,
      CLOCK, NoWorkspaceDeleted.check(), (workspace, cause) -> {
      });

  private ReconcileCapacityWaits.Report reconciled() {
    return await(reconcile.execute());
  }

  private Card card(String id) {
    return purchases.cards.get(WORKSPACE, new CardId(id));
  }

  @Test
  void admitsTheWaitWhoseSlotNoticeWasLost() {
    strict(purchases, DOING, 1, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, NOW.minusSeconds(30),
        "evt-a");

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(1, 1, 0, 0, 0, 0), report);
    assertEquals(DOING, card("card-1").column());
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void expiresTheOverdueWaitOfAFullColumn() {
    strict(purchases, DOING, 1, 1);
    Card waiting = CapacitySamples.waiting(purchases, "card-1", 1, LONG_AGO,
        "evt-a");
    CapacityWait wait = waiting.capacityWait().orElseThrow();

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(1, 0, 0, 1, 0, 0), report);
    assertEquals(TODO, card("card-1").column());
    assertEquals(CapacityWait.State.EXPIRED,
        card("card-1").capacityWait().orElseThrow().state());
    assertTrue(purchases.waits.queued().isEmpty());
    assertEquals(List.of(new CapacityWaitExpired(bySystem("card-1"),
        "run-card-1", REVIEWING, "c-doing")), purchases.log.facts());
    CommandContext context = purchases.log.contexts().get(0);
    assertEquals(new IdempotencyKey(
        "capacity-expiry:card-1:" + wait.since().toEpochMilli()),
        context.idempotencyKey());
    assertEquals("evt-a", context.causationId());
  }

  @Test
  void admitsTheOverdueWaitThatFindsASlotInsteadOfExpiringIt() {
    strict(purchases, DOING, 1, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, LONG_AGO, "evt-a");

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(1, 1, 0, 0, 0, 0), report);
    assertEquals(Optional.empty(), card("card-1").capacityWait());
  }

  @Test
  void leavesTheWaitStillOnTime() {
    strict(purchases, DOING, 1, 1);
    CapacitySamples.waiting(purchases, "card-1", 1, NOW.minusSeconds(30),
        "evt-a");

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(1, 0, 0, 0, 0, 0), report);
    assertEquals(1, purchases.waits.queued().size());
  }

  @Test
  void dropsTheOverdueItemTheCardNoLongerHas() {
    purchases.boards.clear();
    purchases.waits.put(WORKSPACE, ID,
        new CapacityWait(DOING, REVIEWING, new RunId("run-card-9"),
            new CardId("card-9"), new IdempotencyKey("evt-z"), "correlation",
            LONG_AGO, LONG_AGO.plusSeconds(60), CapacityWait.State.WAITING));

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(1, 0, 0, 0, 0, 0), report);
    assertTrue(purchases.waits.queued().isEmpty());
  }

  @Test
  void admitsTheOverdueWaitOfTheCardAlreadyInTheColumnInsteadOfExpiringIt() {
    strict(purchases, DOING, 1, 1);
    CapacitySamples.waiting(purchases, "card-0", 1, LONG_AGO.minusSeconds(60),
        "evt-0");
    Card behind = CapacitySamples.waiting(purchases, "card-1", 2, LONG_AGO,
        "evt-a");
    purchases.cards.put(WORKSPACE, inDoing(behind));

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(2, 1, 0, 1, 0, 0), report);
    assertEquals(Optional.empty(), card("card-1").capacityWait());
    assertTrue(purchases.log.facts().contains(new MilestoneApplied(
        answering("card-1", "evt-a", "correlation-card-1"), "run-card-1",
        "card-1", REVIEWING, "applied", "c-doing")));
    assertEquals(CapacityWait.State.EXPIRED,
        card("card-0").capacityWait().orElseThrow().state());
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
  void expiresAtMostTheLimitOfOneRunAndLeavesTheRestForTheNext() {
    strict(purchases, DOING, 1, 1);
    int overdue = ReconcileCapacityWaits.MOST_EXPIRIES + 1;
    for (int number = 1; number <= overdue; number++) {
      CapacitySamples.waiting(purchases, "card-" + number, number,
          LONG_AGO.plusSeconds(number), "evt-" + number);
    }

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(overdue, 0, 0,
        ReconcileCapacityWaits.MOST_EXPIRIES, 0, 1), report);
    assertEquals(List.of("card-" + overdue), purchases.waits.queued().stream()
        .map(queued -> queued.capacityWait().card().value()).toList());
  }

  @Test
  void admitsInAtMostTheLimitOfColumnsTheOldestFirst() {
    int columns = ReconcileCapacityWaits.MOST_COLUMNS + 1;
    for (int number = 1; number <= columns; number++) {
      Card waiting = CapacitySamples.waiting(purchases, "card-" + number,
          number, NOW.minusSeconds(columns + 1L - number), "evt-" + number);
      CapacityWait elsewhere = new CapacityWait(new ColumnId("c-" + number),
          REVIEWING, new RunId("run-card-" + number), waiting.id(),
          new IdempotencyKey("evt-" + number), "correlation", NOW.minusSeconds(
              columns + 1L - number),
          NOW.plusSeconds(60),
          CapacityWait.State.WAITING);
      await(purchases.waits.drop(WORKSPACE, ID,
          waiting.capacityWait().orElseThrow()));
      purchases.cards.put(WORKSPACE, withWait(waiting, elsewhere));
      purchases.waits.put(WORKSPACE, ID, elsewhere);
    }

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(columns, 0,
        ReconcileCapacityWaits.MOST_COLUMNS, 0, 0, 1), report);
    assertEquals(List.of("card-" + columns), purchases.waits.queued()
        .stream().map(queued -> queued.capacityWait().card().value())
        .toList());
  }

  private static Card withWait(Card card, CapacityWait wait) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(), card.attachments(), card.archival(), card.revision(),
        card.run(), card.delegation(), Optional.of(wait));
  }

  @Test
  void countsTheFailuresAndGoesOn() {
    strict(purchases, DOING, 1, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, LONG_AGO, "evt-a");
    purchases.waits.interfere(() -> {
      throw new IllegalStateException("tabela fora do ar");
    });

    ReconcileCapacityWaits.Report report = reconciled();

    assertEquals(new ReconcileCapacityWaits.Report(1, 0, 0, 0, 2, 0), report);
  }

  private static final WorkspaceId GONE = new WorkspaceId("w-gone");

  private ReconcileCapacityWaits reconcilerThatKnowsTheDeletedWorkspace() {
    InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
    await(closures.markClosed(
        new WorkspaceClosure(GONE, new PersonId("p-9"), "evt-9", NOW)));
    return new ReconcileCapacityWaits(purchases.boards, purchases.columns,
        purchases.cards, purchases.waits, CLOCK,
        new DeletedWorkspaces(closures, new StubWorkspaceStatus()),
        (workspace, cause) -> {
        });
  }

  private void queuedInTheDeletedWorkspace(int number, ColumnId column,
      Instant since, Instant deadline) {
    purchases.waits.put(GONE, ID,
        new CapacityWait(column, REVIEWING, new RunId("run-gone-" + number),
            new CardId("gone-" + number),
            new IdempotencyKey("evt-gone-" + number), "correlation", since,
            deadline, CapacityWait.State.WAITING));
  }

  @Test
  void aDeletedWorkspaceDoesNotTakeTheColumnsOfOneRun() {
    strict(purchases, DOING, 1, 0);
    for (int number = 1; number <= ReconcileCapacityWaits.MOST_COLUMNS; number++) {
      queuedInTheDeletedWorkspace(number, new ColumnId("c-" + number),
          LONG_AGO, NOW.plusSeconds(60));
    }
    CapacitySamples.waiting(purchases, "card-1", 1, NOW.minusSeconds(30),
        "evt-a");

    ReconcileCapacityWaits.Report report = await(
        reconcilerThatKnowsTheDeletedWorkspace().execute());

    assertEquals(1, report.admitted());
    assertEquals(0, report.deferred());
    assertEquals(DOING, card("card-1").column());
  }

  @Test
  void aDeletedWorkspaceDoesNotTakeTheExpiriesOfOneRun() {
    strict(purchases, DOING, 1, 1);
    for (int number = 1; number <= ReconcileCapacityWaits.MOST_EXPIRIES; number++) {
      queuedInTheDeletedWorkspace(number, DOING, LONG_AGO.minusSeconds(60),
          NOW.minusSeconds(3600L + number));
    }
    CapacitySamples.waiting(purchases, "card-1", 1, LONG_AGO, "evt-a");

    ReconcileCapacityWaits.Report report = await(
        reconcilerThatKnowsTheDeletedWorkspace().execute());

    assertEquals(1, report.expired());
    assertEquals(0, report.deferred());
  }
}
