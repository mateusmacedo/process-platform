package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;

class MoveCardStartTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 3, BindingSamples.terms(DOING,
          new MilestoneColumn("Aprovado", DONE)));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final MoveCard moveCard = new MoveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      purchases.tasks, CLOCK);

  @BeforeEach
  void storeTheContractAndTheBinding() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    store(PurchasesBoard.card(CONTRACT, TODO, 1, Position.first(),
        "Contrato"));
    purchases.bindings.put(WORKSPACE, REVIEW);
  }

  private void store(Card card) {
    purchases.cards.put(WORKSPACE, card);
    Column column = purchases.columns.get(WORKSPACE, TODO);
    purchases.columns.put(WORKSPACE,
        new Column(column.id(), column.board(), column.name(),
            column.position(), column.wip(), column.hidden(), column.locked(),
            1, Optional.of(card.position()), column.revision()));
  }

  private CardView moveTo(ColumnId target) {
    return await(moveCard.execute(new MoveCard.Command(WORKSPACE, CONTRACT,
        target, Optional.empty(), Optional.empty(), REQUEST)));
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  @Test
  void reservesTheRunWhenAPersonPutsTheCardInTheTriggerColumn() {
    CardView moved = moveTo(DOING);

    assertEquals(new RunId("run-1"), moved.card().run().orElseThrow().run());
    assertEquals(RunTrigger.COLUMN, moved.card().run().get().trigger());
    assertEquals(moved.card(), purchases.cards.get(WORKSPACE, CONTRACT));
    assertTrue(facts().get(0) instanceof CardMoved);
    assertEquals(new RunStartRequested(occurrence("card-1"), "run-1",
        "card-1", "b-compras", "contract-review", 3, "proc-contratos", 5,
        List.of("Aprovado"), "column", null), facts().get(1));
  }

  @Test
  void answersTheSameRunWhenTheSameMoveArrivesAgain() {
    CardView first = moveTo(DOING);

    CardView again = moveTo(DOING);

    assertEquals(first.card(), again.card());
    assertEquals(2, facts().size());
  }

  @Test
  void movesWithoutStartToAColumnWithoutBinding() {
    CardView moved = moveTo(DONE);

    assertEquals(Optional.empty(), moved.card().run());
    assertEquals(1, facts().size());
  }

  @Test
  void keepsTheRunOfTheCardThatAlreadyHasOne() {
    Card running = CardRunning.reserve(
        purchases.cards.get(WORKSPACE, CONTRACT),
        new CardRunning.Start(new RunId("run-0"), REVIEW, RunTrigger.MANUAL),
        new CommandContext(Actor.of(FixedGrants.ANA),
            new IdempotencyKey("key-0"), "hash-0", "correlation-0"),
        new Authorship(WORKSPACE, Actor.of(FixedGrants.ANA), NOW)).state();
    store(running);

    CardView moved = moveTo(DOING);

    assertEquals(new RunId("run-0"), moved.card().run().orElseThrow().run());
    assertEquals(1, facts().size());
    assertTrue(facts().get(0) instanceof CardMoved);
  }
}
