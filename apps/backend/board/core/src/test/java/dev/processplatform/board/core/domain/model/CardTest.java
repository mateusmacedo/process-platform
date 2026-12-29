package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardCreated;
import dev.processplatform.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.CardRetitled;
import dev.processplatform.board.core.domain.model.CardFact.CardTypeChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardTypeCleared;

class CardTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final CardId ID = new CardId("card-1");
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final Occurrence AT_CARD = new Occurrence("w-1", "card-1",
      "p-ana", "2026-12-05T12:00:00Z");

  private static Card compra() {
    return Card.create(ID, BOARD, TODO, 12, Position.first(), " Comprar ",
        null, BY).state();
  }

  private static Card withParent(Optional<CardId> parent) {
    return new Card(ID, BOARD, TODO, 12, Position.first(), "Comprar", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), parent, 0,
        Revision.unsaved());
  }

  @Test
  void startsInItsColumnWithTheGivenNumberAndTheFact() {
    Change<Card> created = Card.create(ID, BOARD, TODO, 12, Position.first(),
        " Comprar ", " Para a sala ", BY);
    Card card = created.state();

    assertEquals("Comprar", card.title());
    assertEquals("Para a sala", card.description());
    assertEquals(12, card.number());
    assertTrue(card.isIn(TODO));
    assertFalse(card.isIn(DOING));
    assertEquals(Revision.unsaved(), card.revision());
    assertEquals("QD-12", card.code(CodePrefix.standard()));
    assertEquals(
        List.of(new CardCreated(AT_CARD, "b-1", "c-todo", 12, "Comprar")),
        created.facts());
  }

  @Test
  void requiresATitle() {
    Position first = Position.first();
    BoardError error = assertThrows(BoardError.class,
        () -> Card.create(ID, BOARD, TODO, 1, first, " ", null, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
    Card purchase = compra();
    assertThrows(BoardError.class, () -> purchase.retitle(null, BY));
  }

  @Test
  void retitlesWithTheFactOnlyWhenTheTitleChanges() {
    Change<Card> retitled = compra().retitle(" Comprar cadeiras ", BY);

    assertEquals("Comprar cadeiras", retitled.state().title());
    assertEquals(List.of(new CardRetitled(AT_CARD, "Comprar cadeiras")),
        retitled.facts());
    assertTrue(compra().retitle("Comprar", BY).isEmpty());
  }

  @Test
  void changesTheDescriptionWithAFactWithoutTheText() {
    Change<Card> described = compra().changeDescription(" Para a sala ", BY);
    Change<Card> cleared = described.state().changeDescription(null, BY);

    assertEquals("Para a sala", described.state().description());
    assertEquals(List.of(new CardDescriptionChanged(AT_CARD)),
        described.facts());
    assertEquals("", cleared.state().description());
    assertEquals(1, cleared.facts().size());
  }

  @Test
  void keepingTheSameDescriptionChangesNothing() {
    Card card = compra();

    Change<Card> same = card.changeDescription("  ", BY);

    assertSame(card, same.state());
    assertTrue(same.isEmpty());
  }

  @Test
  void keepsTypeAssigneeAndParent() {
    CardId parent = new CardId("card-0");

    Card card = withParent(Optional.of(parent));

    assertEquals(Optional.of(parent), card.parent());
    assertEquals(Optional.empty(), card.type());
    assertEquals(Optional.empty(), card.assignee());
  }

  @Test
  void refusesToBeItsOwnParent() {
    Optional<CardId> itself = Optional.of(ID);
    BoardError error = assertThrows(BoardError.class, () -> withParent(itself));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void movesToAnotherColumnWithTheFact() {
    Position later = Position.after(Position.first()).orElseThrow();

    Change<Card> moved = compra().moveTo(DOING, later, BY);

    assertTrue(moved.state().isIn(DOING));
    assertEquals(later, moved.state().position());
    assertEquals(compra().number(), moved.state().number());
    assertEquals(compra().revision(), moved.state().revision());
    assertEquals(List.of(new CardMoved(AT_CARD, "c-todo", "c-doing",
        later.value())), moved.facts());
  }

  @Test
  void changesPlaceInTheSameColumn() {
    Position later = Position.after(Position.first()).orElseThrow();

    Change<Card> moved = compra().moveTo(TODO, later, BY);

    assertTrue(moved.state().isIn(TODO));
    assertEquals(List.of(new CardMoved(AT_CARD, "c-todo", "c-todo",
        later.value())), moved.facts());
  }

  @Test
  void staysWithoutFactWhenMovedToTheSamePlace() {
    Card card = compra();

    Change<Card> moved = card.moveTo(TODO, card.position(), BY);

    assertTrue(moved.isEmpty());
    assertSame(card, moved.state());
  }

  @Test
  void shiftsWithoutFactKeepingEverythingElse() {
    Card card = compra();
    Position later = Position.after(card.position()).orElseThrow();

    Card shifted = card.shiftedTo(later);

    assertEquals(later, shifted.position());
    assertTrue(shifted.isIn(TODO));
    assertEquals(card.revision(), shifted.revision());
    assertEquals(card.title(), shifted.title());
  }

  @Test
  void rejectsANumberBelowOne() {
    Position first = Position.first();

    assertThrows(IllegalArgumentException.class,
        () -> Card.create(ID, BOARD, TODO, 0, first, "Comprar", null, BY));
    assertThrows(NullPointerException.class,
        () -> Card.create(ID, BOARD, null, 1, first, "Comprar", null, BY));
  }

  @Test
  void refusesATitleLongerThanTheLimit() {
    String tooLong = "x".repeat(Card.TITLE_MAX_LENGTH + 1);

    Position first = Position.first();
    BoardError error = assertThrows(BoardError.class,
        () -> Card.create(ID, BOARD, TODO, 1, first, tooLong, null, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesADescriptionLongerThanTheLimit() {
    String tooLong = "x".repeat(Card.DESCRIPTION_MAX_LENGTH + 1);
    Card card = compra();

    BoardError error = assertThrows(BoardError.class,
        () -> card.changeDescription(tooLong, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  private static final CardTypeId ORDER = new CardTypeId("t-order");
  private static final CardTypeId ASSET = new CardTypeId("t-asset");

  @Test
  void entersATypeWithTheValuesOfItsFields() {
    CardFieldValues values = new CardFieldValues(Map.of("invoice", "NF-1"));

    Change<Card> retyped = CardTyping.retype(compra(), ORDER, values, BY);

    assertEquals(Optional.of(ORDER), retyped.state().type());
    assertEquals(values, retyped.state().fields());
    assertEquals(List.of(new CardTypeChanged(AT_CARD, "t-order")),
        retyped.facts());
  }

  @Test
  void changesOnlyTheValuesWhenTheTypeIsTheSame() {
    Card ordered = CardTyping
        .retype(compra(), ORDER, new CardFieldValues(Map.of("invoice", "NF-1")),
            BY)
        .state();

    Change<Card> refilled = CardTyping.retype(ordered, ORDER,
        new CardFieldValues(Map.of("invoice", "NF-2", "paid", true)), BY);

    assertEquals(List.of(new CardFieldsChanged(AT_CARD,
        List.of("invoice", "paid"))), refilled.facts());
    assertTrue(
        CardTyping.retype(ordered, ORDER, ordered.fields(), BY).isEmpty());
    assertEquals(List.of(new CardTypeChanged(AT_CARD, "t-asset")),
        CardTyping.retype(ordered, ASSET, CardFieldValues.none(), BY).facts());
  }

  @Test
  void goesBackToTheStandardTypeWithoutValues() {
    Card ordered = CardTyping
        .retype(compra(), ORDER, new CardFieldValues(Map.of("invoice", "NF-1")),
            BY)
        .state();

    Change<Card> cleared = CardTyping.clearType(ordered, BY);

    assertEquals(Optional.empty(), cleared.state().type());
    assertTrue(cleared.state().fields().isEmpty());
    assertEquals(List.of(new CardTypeCleared(AT_CARD)), cleared.facts());
    assertTrue(CardTyping.clearType(compra(), BY).isEmpty());
  }

  @Test
  void neverHoldsValuesWithoutAType() {
    Position first = Position.first();
    CardFieldValues values = new CardFieldValues(Map.of("invoice", "NF-1"));
    Checklist noChecklist = Checklist.none();
    Revision unsaved = Revision.unsaved();

    assertThrows(IllegalArgumentException.class,
        () -> new Card(ID, BOARD, TODO, 12, first, "Comprar", "",
            Optional.empty(), values, List.of(), Optional.empty(),
            noChecklist, Optional.empty(), Optional.empty(), 0, unsaved));
  }
}
