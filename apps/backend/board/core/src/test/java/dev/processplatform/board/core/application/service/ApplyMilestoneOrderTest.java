package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;

/**
 * Os pedidos de marco de uma execução chegam pela fila sem ordem garantida:
 * a revisão da execução ({@code aggregateVersion}) decide o que aplica.
 */
class ApplyMilestoneOrderTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(TODO,
          new MilestoneColumn("Em análise", DOING),
          new MilestoneColumn("Aprovado", DONE)));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ApplyMilestone applyMilestone = new ApplyMilestone(
      purchases.boards, purchases.columns, purchases.cards, purchases.bindings,
      purchases.waits, Duration.ofHours(24), CLOCK);

  @BeforeEach
  void storeTheRunningContract() {
    purchases.bindings.put(WORKSPACE, REVIEW);
    ExecutionSamples.store(purchases,
        ExecutionSamples.running(PurchasesBoard.card(CONTRACT, TODO, 1,
            Position.first(), "Contrato"), REVIEW, "run-1"));
  }

  private Handling apply(String eventId, String milestone, long runVersion) {
    return await(applyMilestone.execute(new ApplyMilestone.Command(
        ExecutionSamples.delivery(eventId), new RunId("run-1"), CONTRACT,
        milestone, runVersion)));
  }

  private Card contract() {
    return purchases.cards.get(WORKSPACE, CONTRACT);
  }

  private long answeredVersion() {
    return contract().run().map(RunReservation::milestoneVersion)
        .orElseThrow();
  }

  private DomainFact lastFact() {
    List<DomainFact> facts = purchases.log.facts();
    return facts.get(facts.size() - 1);
  }

  @Test
  void refusesAsSupersededTheOlderRequestThatArrivesAfterANewerOne() {
    apply("evt-approved", "Aprovado", 9);

    Handling late = apply("evt-review", "Em análise", 7);

    assertEquals(Handling.refused("milestone_superseded"), late);
    assertEquals(DONE, contract().column());
    assertTrue(lastFact() instanceof MilestoneRefused refused
        && refused.milestone().equals("Em análise")
        && refused.reason().equals("milestone_superseded"));
    assertEquals(9, answeredVersion());
  }

  @Test
  void appliesTheNewerRequestThatArrivesFirstAndRemembersItsRevision() {
    Handling ahead = apply("evt-approved", "Aprovado", 9);

    assertEquals(Handling.Kind.APPLIED, ahead.kind());
    assertEquals(DONE, contract().column());
    assertEquals(9, answeredVersion());
  }

  @Test
  void appliesARequestAfterAGapInTheRevisionsOfTheRun() {
    apply("evt-review", "Em análise", 3);

    Handling afterGap = apply("evt-approved", "Aprovado", 12);

    assertEquals(Handling.Kind.APPLIED, afterGap.kind());
    assertEquals(DONE, contract().column());
    assertEquals(12, answeredVersion());
  }

  @Test
  void appliesTheRequestOfTheSameRevisionAgainWithoutGoingBack() {
    apply("evt-review", "Em análise", 7);

    Handling repeated = apply("evt-review-2", "Em análise", 7);

    assertEquals("already in the column", repeated.detail());
    assertEquals(DOING, contract().column());
    assertEquals(7, answeredVersion());
  }

  @Test
  void appliesTheRequestWithoutARevisionAsBefore() {
    apply("evt-approved", "Aprovado", 9);

    Handling unknown = apply("evt-review", "Em análise", 0);

    assertEquals(Handling.Kind.APPLIED, unknown.kind());
    assertEquals(DOING, contract().column());
    assertEquals(9, answeredVersion());
  }

  @Test
  void refusesAReservationWithANegativeRevision() {
    RunReservation read = contract().run().orElseThrow();

    assertThrows(IllegalArgumentException.class,
        () -> withMilestoneVersion(read, -1));
  }

  @Test
  void refusesANegativeRevision() {
    Delivery delivery = ExecutionSamples.delivery("evt-1");
    RunId run = new RunId("run-1");

    assertThrows(IllegalArgumentException.class,
        () -> new ApplyMilestone.Command(delivery, run, CONTRACT, "Aprovado",
            -1));
  }

  private static RunReservation withMilestoneVersion(RunReservation read,
      long milestoneVersion) {
    return new RunReservation(read.run(), read.binding(),
        read.bindingVersion(), read.process(), read.trigger(),
        read.requestedBy(), read.requestKey(), read.reservedAt(),
        milestoneVersion);
  }
}
