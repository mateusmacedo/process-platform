package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;
import dev.processplatform.board.core.domain.model.CardFact.WipLimitExceeded;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WipLimit;

class ApplyMilestoneTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final ColumnId GONE = new ColumnId("c-gone");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(TODO,
          new MilestoneColumn("Em análise", DOING),
          new MilestoneColumn("Aprovado", DONE),
          new MilestoneColumn("Arquivo morto", GONE)));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ApplyMilestone applyMilestone = new ApplyMilestone(
      purchases.boards, purchases.columns, purchases.cards, purchases.bindings,
      purchases.waits, Duration.ofHours(24), CLOCK);

  @BeforeEach
  void storeTheRunningContract() {
    purchases.bindings.put(WORKSPACE, REVIEW);
    ExecutionSamples.store(purchases, running(TODO));
  }

  private static Card running(ColumnId column) {
    return ExecutionSamples.running(PurchasesBoard.card(CONTRACT, column, 1,
        Position.first(), "Contrato"), REVIEW, "run-1");
  }

  private Handling apply(String run, String milestone) {
    return await(applyMilestone.execute(new ApplyMilestone.Command(
        ExecutionSamples.delivery("evt-1"), new RunId(run), CONTRACT,
        milestone)));
  }

  private Card contract() {
    return purchases.cards.get(WORKSPACE, CONTRACT);
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  private static Occurrence bySystem() {
    return new Occurrence(WORKSPACE.value(), "card-1", "system",
        NOW.toString());
  }

  /** A ocorrência da resposta, com a causa e a correlação do pedido. */
  private static Occurrence answering() {
    return bySystem().causedBy(new Causation("evt-1", "correlation-run"));
  }

  @Test
  void movesTheCardToTheMilestoneColumnAndAnswersApplied() {
    Handling handling = apply("run-1", "Em análise");

    assertEquals(Handling.Kind.APPLIED, handling.kind());
    assertEquals(DOING, contract().column());
    assertTrue(facts().get(0) instanceof CardMoved);
    assertEquals(new MilestoneApplied(answering(), "run-1", "card-1",
        "Em análise", "applied", "c-doing"), facts().get(1));
  }

  @Test
  void writesTheAnswerUnderTheEventIdAndTheCorrelationOfTheMessage() {
    apply("run-1", "Em análise");

    CommandContext context = purchases.log.contexts().get(0);
    assertEquals("evt-1", context.idempotencyKey().value());
    assertEquals("correlation-run", context.correlationId());
    assertTrue(context.actor().isSystem());
  }

  @Test
  void entersAColumnAboveItsHardLimit() {
    purchases.storeColumn(DOING, Optional.of(new WipLimit(1, true)), false,
        false, 1);

    Handling handling = apply("run-1", "Em análise");

    assertEquals(Handling.Kind.APPLIED, handling.kind());
    assertEquals(DOING, contract().column());
    assertTrue(facts().stream().anyMatch(WipLimitExceeded.class::isInstance));
  }

  @Test
  void answersAppliedWithoutMovingTheCardAlreadyInTheColumn() {
    purchases.cards.put(WORKSPACE, running(DOING));

    Handling handling = apply("run-1", "Em análise");

    assertEquals("already in the column", handling.detail());
    assertEquals(List.of(new MilestoneApplied(answering(), "run-1", "card-1",
        "Em análise", "applied", "c-doing")), facts());
  }

  @Test
  void refusesAColumnThatTheBoardNoLongerHas() {
    Handling handling = apply("run-1", "Arquivo morto");

    assertEquals(Handling.refused("column_removed"), handling);
    assertEquals(List.of(new MilestoneRefused(answering(), "run-1", "card-1",
        "Arquivo morto", "refused", "c-gone", "column_removed")), facts());
    assertEquals(TODO, contract().column());
  }

  @Test
  void refusesTheLockedMilestoneColumn() {
    purchases.storeColumn(DONE, Optional.empty(), false, true, 0);

    Handling handling = apply("run-1", "Aprovado");

    assertEquals(Handling.refused("column_locked"), handling);
    assertTrue(facts().get(0) instanceof MilestoneRefused);
  }

  @Test
  void refusesAnArchivedCard() {
    Card read = contract();
    purchases.cards.put(WORKSPACE, new Card(read.id(), read.board(),
        read.column(), read.number(), read.position(), read.title(),
        read.description(), read.type(), read.fields(), read.labels(),
        read.due(), read.checklist(), read.assignee(), read.parent(),
        read.blockers(), read.relations(), read.children(),
        read.attachments(), Optional.of(new Archival(NOW, CONTRACT)),
        read.revision(), read.run()));

    assertEquals(Handling.refused("card_archived"),
        apply("run-1", "Em análise"));
  }

  @Test
  void answersNothingToARunThatNoLongerHoldsTheCard() {
    Handling handling = apply("run-0", "Em análise");

    assertEquals(Handling.Kind.IGNORED, handling.kind());
    assertTrue(facts().isEmpty());
  }

  @Test
  void answersNothingToAMilestoneTheBindingDoesNotKnow() {
    assertEquals(Handling.Kind.IGNORED, apply("run-1", "Pago").kind());
  }

  @Test
  void answersNothingWhenThePinnedVersionIsMissing() {
    purchases.bindings.clear();

    assertEquals(Handling.Kind.IGNORED, apply("run-1", "Em análise").kind());
  }

  @Test
  void answersNothingForACardThatDoesNotExist() {
    purchases.cards.clear();

    assertEquals(Handling.Kind.IGNORED, apply("run-1", "Em análise").kind());
  }

  @Test
  void answersNothingForACardOfABoardThatDoesNotExist() {
    purchases.boards.clear();

    assertEquals(Handling.Kind.IGNORED, apply("run-1", "Em análise").kind());
  }
}
