package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;

class BoardCardTypesTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final Instant EARLY = Instant.parse("2026-12-01T10:00:00Z");
  private static final Instant LATE = Instant.parse("2026-12-02T10:00:00Z");

  private static CardType type(String id, String name, Instant createdAt) {
    return new CardType(new CardTypeId(id), BOARD, name, Color.INFO,
        CardFields.none(), 0, createdAt, new Revision(1));
  }

  private static final CardType ORDER = type("t-b", "Pedido", EARLY);
  private static final CardType ASSET = type("t-a", "Patrimônio", LATE);
  private static final CardType EXPENSE = type("t-c", "Despesa", EARLY);
  private final BoardCardTypes catalog = new BoardCardTypes(
      List.of(ASSET, EXPENSE, ORDER));

  @Test
  void listsTheTypesInTheOrderTheyWereCreated() {
    assertEquals(List.of(ORDER, EXPENSE, ASSET), catalog.ordered());
  }

  @Test
  void findsATypeOrAnswersNotFound() {
    assertEquals(Optional.of(ASSET), catalog.find(new CardTypeId("t-a")));
    assertEquals(ORDER, catalog.require(new CardTypeId("t-b")));
    CardTypeId unknown = new CardTypeId("t-x");
    BoardError missing = assertThrows(BoardError.class,
        () -> catalog.require(unknown));
    assertEquals(Code.NOT_FOUND, missing.code());
  }

  @Test
  void refusesTheNameOfAnotherTypeOrOfTheStandardType() {
    BoardError taken = assertThrows(BoardError.class,
        () -> catalog.requireNameFree(" PATRIMONIO ", Optional.empty()));
    BoardError standard = assertThrows(BoardError.class,
        () -> catalog.requireNameFree("cartao", Optional.empty()));

    assertEquals(Code.CONFLICT, taken.code());
    assertEquals(Code.CONFLICT, standard.code());
    assertDoesNotThrow(
        () -> catalog.requireNameFree("Patrimônio", Optional.of(ASSET.id())));
    assertDoesNotThrow(
        () -> catalog.requireNameFree("Viagem", Optional.empty()));
  }
}
