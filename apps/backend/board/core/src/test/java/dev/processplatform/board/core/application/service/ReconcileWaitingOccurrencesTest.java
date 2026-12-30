package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.OccurrenceWait;

class ReconcileWaitingOccurrencesTest {

  private static final Instant EARLIER = NOW.minusSeconds(120);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AtomicInteger born = new AtomicInteger();
  private final ReconcileWaitingOccurrences reconcile = new ReconcileWaitingOccurrences(
      purchases.occurrencePorts(),
      () -> new CardId("card-new-" + born.incrementAndGet()), CLOCK,
      (workspace, cause) -> {
      });

  @BeforeEach
  void bound() {
    purchases.bindings.put(WORKSPACE,
        OccurrenceSamples.binding(2, AutomatedMoveAtCapacity.WAIT));
  }

  private ReconcileWaitingOccurrences.Report reconciled() {
    return await(reconcile.execute());
  }

  private void waitingIn(ColumnId column, String occurrence, Instant since) {
    purchases.occurrences.put(WORKSPACE,
        new OccurrenceWait(OccurrenceSamples.request(occurrence), column,
            since, new Causation("evt-" + occurrence, "correlation-1"),
            ChainLink.person()));
  }

  @Test
  void hasNothingToDoWithoutOccurrences() {
    assertEquals(
        new ReconcileWaitingOccurrences.Report(0, List.of(), 0, 0),
        reconciled());
  }

  @Test
  void createsTheCardsOfTheOccurrencesThatNowHaveRoom() {
    strict(purchases, DOING, 1, 0);
    OccurrenceSamples.waiting(purchases, "order:1", EARLIER);
    OccurrenceSamples.waiting(purchases, "order:2", NOW);

    ReconcileWaitingOccurrences.Report report = reconciled();

    assertEquals(2, report.found());
    assertEquals(List.of("order:1"), report.outcomes().stream()
        .map(outcome -> outcome.waiting().request().occurrence().id())
        .toList());
    assertEquals(0, report.failed());
    assertEquals(1, purchases.occurrences.queued().size());
  }

  @Test
  void countsTheColumnThatFailsAndGoesOnWithTheOthers() {
    waitingIn(TODO, "order:1", EARLIER);
    waitingIn(DOING, "order:2", NOW);
    int[] reads = {0};
    purchases.occurrences.interfereWithReads(() -> {
      reads[0]++;
      if (reads[0] == 1) {
        throw new IllegalStateException("tabela fora do ar");
      }
    });

    ReconcileWaitingOccurrences.Report report = reconciled();

    assertEquals(1, report.failed());
    assertEquals(1, report.outcomes().size());
    assertEquals("order:2", report.outcomes().get(0).waiting().request()
        .occurrence().id());
  }

  @Test
  void leavesTheColumnsBeyondTheMostOfARunForTheNextOne() {
    for (int number = 0; number < ReconcileWaitingOccurrences.MOST_COLUMNS
        + 2; number++) {
      waitingIn(new ColumnId("c-" + number), "order:" + number,
          EARLIER.plusSeconds(number));
    }

    assertEquals(2, reconciled().deferred());
  }
}
