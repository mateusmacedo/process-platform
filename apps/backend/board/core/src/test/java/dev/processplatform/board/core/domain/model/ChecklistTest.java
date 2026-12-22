package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardChecklistChanged;

class ChecklistTest {

  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final ChecklistItemId QUOTE = new ChecklistItemId("i-1");
  private static final ChecklistItemId PAY = new ChecklistItemId("i-2");

  private static Card cardWith(Checklist checklist) {
    return new Card(new CardId("card-1"), new BoardId("b-1"),
        new ColumnId("c-todo"), 1, Position.first(), "Comprar café", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        checklist, Optional.empty(), Optional.empty(), 0, new Revision(1));
  }

  private static Checklist quoteDoneAndPay() {
    return new Checklist(List.of(new ChecklistItem(QUOTE, "Cotar", true),
        new ChecklistItem(PAY, "Pagar", false)));
  }

  private static void assertFails(Code code, Runnable action) {
    BoardError error = assertThrows(BoardError.class, action::run);
    assertEquals(code, error.code());
  }

  @Test
  void addsTheItemNotDoneAtTheEndWithTheProgress() {
    Change<Card> change = CardChecklist.addChecklistItem(
        cardWith(quoteDoneAndPay()), new ChecklistItemId("i-3"),
        " Guardar nota ", BY);

    List<ChecklistItem> items = change.state().checklist().items();
    assertEquals(new ChecklistItem(new ChecklistItemId("i-3"), "Guardar nota",
        false), items.get(2));
    assertEquals(
        List.of(new CardChecklistChanged(BY.occurrence("card-1"), 1, 3)),
        change.facts());
  }

  @Test
  void refusesABlankOrTooLongItem() {
    Card card = cardWith(Checklist.none());
    ChecklistItemId id = new ChecklistItemId("i-3");

    assertFails(Code.INVALID_INPUT,
        () -> CardChecklist.addChecklistItem(card, id, " ", BY));
    assertFails(Code.INVALID_INPUT,
        () -> CardChecklist.addChecklistItem(card, id,
            "x".repeat(ChecklistItem.TEXT_MAX_LENGTH + 1), BY));
  }

  @Test
  void refusesMoreItemsThanTheChecklistHolds() {
    List<ChecklistItem> full = new ArrayList<>();
    for (int index = 0; index < Checklist.MAX_ITEMS; index++) {
      full.add(new ChecklistItem(new ChecklistItemId("i-" + index),
          "Item " + index, false));
    }
    Card card = cardWith(new Checklist(full));

    assertFails(Code.CONFLICT, () -> CardChecklist.addChecklistItem(card,
        new ChecklistItemId("i-x"), "Mais um", BY));
  }

  @Test
  void checksAndUnchecksTheItemOnce() {
    Card card = cardWith(quoteDoneAndPay());

    Change<Card> checked = CardChecklist.checkChecklistItem(card, PAY, BY);
    Change<Card> unchecked = CardChecklist.uncheckChecklistItem(card, QUOTE,
        BY);

    assertEquals(2, checked.state().checklist().done());
    assertEquals(
        List.of(new CardChecklistChanged(BY.occurrence("card-1"), 2, 2)),
        checked.facts());
    assertEquals(0, unchecked.state().checklist().done());
    assertTrue(CardChecklist.checkChecklistItem(card, QUOTE, BY).isEmpty());
    assertTrue(CardChecklist.uncheckChecklistItem(card, PAY, BY).isEmpty());
  }

  @Test
  void removesTheItemWithTheProgress() {
    Change<Card> change = CardChecklist.removeChecklistItem(
        cardWith(quoteDoneAndPay()), PAY,
        BY);

    assertEquals(List.of(new ChecklistItem(QUOTE, "Cotar", true)),
        change.state().checklist().items());
    assertEquals(
        List.of(new CardChecklistChanged(BY.occurrence("card-1"), 1, 1)),
        change.facts());
  }

  @Test
  void answersNotFoundForAnItemOutsideTheChecklist() {
    Card card = cardWith(quoteDoneAndPay());
    ChecklistItemId unknown = new ChecklistItemId("i-x");

    assertFails(Code.NOT_FOUND,
        () -> CardChecklist.checkChecklistItem(card, unknown, BY));
    assertFails(Code.NOT_FOUND,
        () -> CardChecklist.uncheckChecklistItem(card, unknown, BY));
    assertFails(Code.NOT_FOUND,
        () -> CardChecklist.removeChecklistItem(card, unknown, BY));
  }

  @Test
  void countsTheItemsDoneAndTheTotal() {
    assertEquals(1, quoteDoneAndPay().done());
    assertEquals(2, quoteDoneAndPay().total());
    assertTrue(Checklist.none().isEmpty());
  }
}
