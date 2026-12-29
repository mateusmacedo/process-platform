package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeAdded;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeFieldsDefined;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRecolored;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRemoved;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRenamed;

class CardTypeTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final CardTypeId ID = new CardTypeId("t-1");
  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), NOW);
  private static final Occurrence AT = BY.occurrence("t-1");
  private static final CardFields AMOUNT = new CardFields(
      List.of(new CardField("amount", "Valor", CardFieldKind.NUMBER,
          List.of(), Optional.empty(), false)));

  private static CardType stored(int usage) {
    return new CardType(ID, BOARD, "Pedido", Color.INFO, AMOUNT, usage, NOW,
        new Revision(1));
  }

  @Test
  void entersTheCatalogWithItsFieldsAndTheFact() {
    Change<CardType> created = CardType.create(ID, BOARD, " Pedido ",
        Color.INFO, AMOUNT, BY);

    assertEquals(new CardType(ID, BOARD, "Pedido", Color.INFO, AMOUNT, 0, NOW,
        Revision.unsaved()), created.state());
    assertEquals(List.of(new CardTypeAdded(AT, "b-1", "Pedido", "info",
        List.of("amount"))), created.facts());
  }

  @Test
  void renamesAndRecolorsWithAFactEach() {
    CardType type = stored(0);

    assertEquals(List.of(new CardTypeRenamed(AT, "Compra")),
        type.rename(" Compra ", BY).facts());
    assertEquals(List.of(new CardTypeRecolored(AT, "danger")),
        type.recolor(Color.DANGER, BY).facts());
    assertTrue(type.rename("Pedido", BY).isEmpty());
    assertTrue(type.recolor(Color.INFO, BY).isEmpty());
  }

  @Test
  void definesNewFieldsAndKeepsTheSameOnesWithoutAFact() {
    CardType type = stored(2);
    CardFields more = new CardFields(List.of(AMOUNT.fields().get(0),
        new CardField("paid", "Pago", CardFieldKind.BOOLEAN, List.of(),
            Optional.empty(), true)));

    Change<CardType> defined = type.defineFields(more, BY);

    assertEquals(more, defined.state().fields());
    assertEquals(2, defined.state().usage());
    assertEquals(List.of(new CardTypeFieldsDefined(AT,
        List.of("amount", "paid"))), defined.facts());
    assertTrue(type.defineFields(AMOUNT, BY).isEmpty());
  }

  @Test
  void leavesTheCatalogOnlyWhenNoCardUsesIt() {
    CardType used = stored(3);
    BoardError inUse = assertThrows(BoardError.class, () -> used.remove(BY));

    assertEquals(Code.CARD_TYPE_IN_USE, inUse.code());
    assertEquals(List.of(new CardTypeRemoved(AT)),
        stored(0).remove(BY).facts());
  }

  @Test
  void keepsTheNameAndTheUsageValid() {
    String tooLong = "x".repeat(81);
    Revision unsaved = Revision.unsaved();

    assertThrows(BoardError.class, () -> new CardType(ID, BOARD, tooLong,
        Color.INFO, AMOUNT, 0, NOW, unsaved));
    assertThrows(IllegalArgumentException.class, () -> new CardType(ID, BOARD,
        "Pedido", Color.INFO, AMOUNT, -1, NOW, unsaved));
    assertEquals("pedido de compra",
        new CardType(ID, BOARD, " Pédido de Compra ", Color.INFO, AMOUNT, 0,
            NOW, unsaved).nameKey());
  }
}
