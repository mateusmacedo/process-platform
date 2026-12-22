package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardCreated;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WipLimit;

class CreateCardTest {

  private static final CardId FIRST = new CardId("card-1");
  private static final CardId SECOND = new CardId("card-2");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final Deque<CardId> ids = new ArrayDeque<>(List.of(FIRST, SECOND));
  private final CreateCard createCard = new CreateCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      ids::removeFirst, CLOCK);

  private CardView create(ColumnId column, String title) {
    return await(createCard.execute(
        new CreateCard.Command(WORKSPACE, ID, column, title, null, REQUEST)));
  }

  private Board storedBoard() {
    return purchases.boards.get(WORKSPACE, ID);
  }

  private void limitTodo(boolean strict) {
    Column todo = purchases.columns.get(WORKSPACE, TODO);
    purchases.columns.put(WORKSPACE,
        new Column(todo.id(), todo.board(), todo.name(), todo.position(),
            Optional.of(new WipLimit(1, strict)), false, false, 1,
            todo.cardsEnd(), todo.revision()));
  }

  @Test
  void createsTheCardAtTheEndOfTheColumnWithTheNextNumber() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardView created = create(TODO, " Comprar café ");

    Card card = created.card();
    assertEquals(FIRST, card.id());
    assertEquals("Comprar café", card.title());
    assertEquals(1, card.number());
    assertEquals("QD-1", created.code());
    assertTrue(card.isIn(TODO));
    assertEquals(Position.first(), card.position());
    assertEquals(new Revision(1), card.revision());
    assertEquals(card, purchases.cards.get(WORKSPACE, FIRST));
    assertEquals(List.of(new CardCreated(occurrence(FIRST.value()),
        "b-compras", "c-todo", 1, "Comprar café")), purchases.log.facts());
    assertEquals(List.of(REQUEST.by(Actor.of(FixedGrants.ANA))),
        purchases.log.contexts());
  }

  @Test
  void countsTheCardInTheBoardAndInTheColumn() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    create(TODO, "Comprar café");

    assertEquals(2, storedBoard().nextNumber());
    assertEquals(1, storedBoard().cardCount());
    assertEquals(SAVED, storedBoard().revision());
    Column todo = purchases.columns.get(WORKSPACE, TODO);
    assertEquals(1, todo.occupancy());
    assertEquals(Optional.of(Position.first()), todo.cardsEnd());
    assertEquals(SAVED.next(), todo.revision());
  }

  @Test
  void placesTheNextCardAfterTheLastOne() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    Card first = create(TODO, "Comprar café").card();

    CardView second = create(TODO, "Pagar boleto");

    assertEquals(2, second.card().number());
    assertEquals("QD-2", second.code());
    assertTrue(second.card().position().compareTo(first.position()) > 0);
  }

  @Test
  void keepsTheDescriptionThatComes() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    CardView created = await(createCard.execute(new CreateCard.Command(
        WORKSPACE, ID, DOING, "Comprar café", " Do mês ", REQUEST)));

    assertEquals("Do mês", created.card().description());
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.CREATE, BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN, createCard.execute(
        new CreateCard.Command(WORKSPACE, ID, TODO, "Comprar café", null,
            REQUEST)));

    assertNull(purchases.cards.get(WORKSPACE, FIRST));
  }

  @Test
  void answersNotFoundForABoardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, createCard.execute(new CreateCard.Command(
        OTHER_WORKSPACE, ID, TODO, "Comprar café", null, REQUEST)));
  }

  @Test
  void refusesAColumnOfAnotherBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    ColumnId elsewhere = new ColumnId("c-elsewhere");
    purchases.columns.put(WORKSPACE, new Column(elsewhere,
        new BoardId("b-other"), "Outra", Position.first(), Optional.empty(),
        false, false, 0, Optional.empty(), Revision.unsaved()));

    assertFails(Code.INVALID_INPUT, createCard.execute(new CreateCard.Command(
        WORKSPACE, ID, elsewhere, "Comprar café", null, REQUEST)));
  }

  @Test
  void refusesABlankTitle() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.INVALID_INPUT, createCard
        .execute(
            new CreateCard.Command(WORKSPACE, ID, TODO, "  ", null, REQUEST)));

    assertEquals(0, purchases.columns.get(WORKSPACE, TODO).occupancy());
  }

  @Test
  void refusesALockedColumn() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.storeColumn(TODO, Optional.empty(), false, true, 0);

    assertFails(Code.COLUMN_LOCKED, createCard.execute(
        new CreateCard.Command(WORKSPACE, ID, TODO, "Comprar café", null,
            REQUEST)));
  }

  @Test
  void refusesAColumnFullUnderAStrictLimit() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    limitTodo(true);

    assertFails(Code.COLUMN_WIP_LIMIT, createCard.execute(
        new CreateCard.Command(WORKSPACE, ID, TODO, "Comprar café", null,
            REQUEST)));

    assertEquals(1, storedBoard().nextNumber());
  }

  @Test
  void acceptsAColumnFullUnderAFlexibleLimit() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    limitTodo(false);

    create(TODO, "Comprar café");

    assertEquals(2, purchases.columns.get(WORKSPACE, TODO).occupancy());
  }

  @Test
  void triesAgainWhenAnotherRequestTakesTheNumber() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.interfere(() -> {
      purchases.boards.put(storedBoard().numberNextCard().board());
      purchases.cards.interfere(() -> {
      });
    });

    CardView created = create(TODO, "Comprar café");

    assertEquals(2, created.card().number());
    assertEquals(2, purchases.cards.creations());
  }

  @Test
  void givesUpAfterTheLastAttempt() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.interfere(() -> purchases.boards
        .put(storedBoard().numberNextCard().board()));

    assertFails(Code.CONFLICT, createCard.execute(
        new CreateCard.Command(WORKSPACE, ID, TODO, "Comprar café", null,
            REQUEST)));

    assertEquals(WriteAttempts.ATTEMPTS, purchases.cards.creations());
    assertNull(purchases.cards.get(WORKSPACE, FIRST));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, createCard.execute(new CreateCard.Command(
        WORKSPACE, new BoardId("b-unknown"), TODO, "Comprar café", null,
        REQUEST)));
  }
}
