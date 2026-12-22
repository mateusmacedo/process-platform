package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardDueChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardDueCleared;
import dev.processplatform.board.core.domain.model.CardFact.CardDueCompleted;
import dev.processplatform.board.core.domain.model.CardFact.CardDueReopened;

class CardDueTest {

  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final LocalDate DAY = LocalDate.parse("2026-12-10");

  private static Card cardWith(Optional<CardDue> due) {
    return new Card(new CardId("card-1"), new BoardId("b-1"),
        new ColumnId("c-todo"), 1, Position.first(), "Comprar café", "",
        Optional.empty(), CardFieldValues.none(), List.of(), due,
        Checklist.none(), Optional.empty(), Optional.empty(), 0,
        new Revision(1));
  }

  @Test
  void readsADateThatExistsInTheCalendar() {
    assertEquals(LocalDate.of(2028, 2, 29), CardDue.dateOf("2028-02-29"));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "2026-2-1", "10/12/2026", "2026-02-29",
      "2026-13-01", "+2026-12-10"})
  void refusesWhatIsNotADateOfTheCalendar(String text) {
    BoardError error = assertThrows(BoardError.class,
        () -> CardDue.dateOf(text));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void schedulesTheDueWithTheFact() {
    Change<Card> change = CardScheduling.scheduleDue(cardWith(Optional.empty()),
        DAY, BY);

    assertEquals(Optional.of(new CardDue(DAY, false)), change.state().due());
    assertEquals(
        List.of(new CardDueChanged(BY.occurrence("card-1"), "2026-12-10")),
        change.facts());
  }

  @Test
  void keepsTheDoneMarkWhenTheDateChanges() {
    Change<Card> change = CardScheduling.scheduleDue(
        cardWith(Optional.of(new CardDue(DAY, true))), DAY.plusDays(3), BY);

    assertEquals(Optional.of(new CardDue(DAY.plusDays(3), true)),
        change.state().due());
  }

  @Test
  void keepsTheCardWhenTheDateIsTheSame() {
    assertTrue(CardScheduling
        .scheduleDue(cardWith(Optional.of(new CardDue(DAY, false))), DAY, BY)
        .isEmpty());
  }

  @Test
  void clearsTheDueWithItsDoneMark() {
    Change<Card> change = CardScheduling
        .clearDue(cardWith(Optional.of(new CardDue(DAY, true))), BY);

    assertEquals(Optional.empty(), change.state().due());
    assertEquals(List.of(new CardDueCleared(BY.occurrence("card-1"))),
        change.facts());
    assertTrue(
        CardScheduling.clearDue(cardWith(Optional.empty()), BY).isEmpty());
  }

  @Test
  void completesTheDueOnce() {
    Card pending = cardWith(Optional.of(new CardDue(DAY, false)));

    Change<Card> change = CardScheduling.completeDue(pending, BY);

    assertEquals(Optional.of(new CardDue(DAY, true)), change.state().due());
    assertEquals(List.of(new CardDueCompleted(BY.occurrence("card-1"))),
        change.facts());
    assertTrue(CardScheduling.completeDue(change.state(), BY).isEmpty());
  }

  @Test
  void refusesToCompleteACardWithoutDue() {
    Card card = cardWith(Optional.empty());

    BoardError error = assertThrows(BoardError.class,
        () -> CardScheduling.completeDue(card, BY));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void reopensTheDoneDueAndKeepsTheOthers() {
    Change<Card> change = CardScheduling
        .reopenDue(cardWith(Optional.of(new CardDue(DAY, true))), BY);

    assertEquals(Optional.of(new CardDue(DAY, false)), change.state().due());
    assertEquals(List.of(new CardDueReopened(BY.occurrence("card-1"))),
        change.facts());
    assertTrue(CardScheduling
        .reopenDue(cardWith(Optional.of(new CardDue(DAY, false))), BY)
        .isEmpty());
    assertTrue(
        CardScheduling.reopenDue(cardWith(Optional.empty()), BY).isEmpty());
  }
}
