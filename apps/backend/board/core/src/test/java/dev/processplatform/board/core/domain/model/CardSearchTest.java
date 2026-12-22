package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;

class CardSearchTest {

  private static final Card COFFEE = new Card(new CardId("card-1"),
      new BoardId("b-1"), new ColumnId("c-todo"), 12, Position.first(),
      "Comprar Café do mês", "", Optional.empty(), CardFieldValues.none(),
      List.of(), Optional.empty(), Checklist.none(),
      Optional.empty(),
      Optional.empty(), 0, Revision.unsaved());

  private static CardSearch search(String query) {
    return CardSearch.of(query, CodePrefix.standard());
  }

  @Test
  void acceptsEveryCardWithoutWords() {
    assertTrue(search(null).matches(COFFEE));
    assertTrue(search("   ").matches(COFFEE));
    assertEquals(List.of(), search(" ").words());
  }

  @Test
  void findsTheTitleWithoutAccentsOrCase() {
    assertTrue(search("CAFE").matches(COFFEE));
    assertTrue(search("comp").matches(COFFEE));
  }

  @Test
  void requiresEveryWord() {
    assertTrue(search("café  mês").matches(COFFEE));
    assertFalse(search("café chá").matches(COFFEE));
  }

  @Test
  void findsTheCodeByTheCurrentPrefix() {
    assertTrue(search("qd-12").matches(COFFEE));
    CardSearch withOtherPrefix = CardSearch.of("cmp-12",
        new CodePrefix("CMP"));

    assertTrue(withOtherPrefix.matches(COFFEE));
    assertFalse(search("cmp-12").matches(COFFEE));
  }

  @Test
  void refusesAQueryLongerThanTheLimit() {
    String tooLong = "x".repeat(CardSearch.QUERY_MAX_LENGTH + 1);

    BoardError error = assertThrows(BoardError.class, () -> search(tooLong));

    assertEquals(Code.INVALID_INPUT, error.code());
  }
}
