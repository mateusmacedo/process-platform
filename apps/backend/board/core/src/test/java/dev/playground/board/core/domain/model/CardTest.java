package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CardTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final CardId ID = new CardId("card-1");

  private static Card compra() {
    return Card.create(ID, BOARD, TODO, 12, Position.first(), " Comprar ");
  }

  @Test
  void startsInItsColumnWithTheGivenNumber() {
    Card card = compra();

    assertEquals("Comprar", card.title());
    assertEquals("", card.description());
    assertEquals(12, card.number());
    assertTrue(card.isIn(TODO));
    assertFalse(card.isIn(DOING));
    assertEquals(Revision.unsaved(), card.revision());
    assertEquals("QD-12", card.code(CodePrefix.standard()));
  }

  @Test
  void requiresATitle() {
    BoardError error = assertThrows(BoardError.class,
        () -> Card.create(ID, BOARD, TODO, 1, Position.first(), " "));

    assertEquals(Code.INVALID_INPUT, error.code());
    assertThrows(BoardError.class, () -> compra().retitled(null));
  }

  @Test
  void changesItsData() {
    CardTypeId type = new CardTypeId("t-1");
    PersonId ana = new PersonId("person-1");
    CardId parent = new CardId("card-0");

    Card changed = compra().retitled("Comprar cadeiras")
        .withDescription(" Para a sala ").withType(Optional.of(type))
        .withAssignee(Optional.of(ana)).withParent(Optional.of(parent));

    assertEquals("Comprar cadeiras", changed.title());
    assertEquals("Para a sala", changed.description());
    assertEquals(Optional.of(type), changed.type());
    assertEquals(Optional.of(ana), changed.assignee());
    assertEquals(Optional.of(parent), changed.parent());
    assertEquals("", changed.withDescription(null).description());
  }

  @Test
  void refusesToBeItsOwnParent() {
    BoardError error = assertThrows(BoardError.class,
        () -> compra().withParent(Optional.of(ID)));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void movesToAnotherColumnOrPlace() {
    Position later = Position.after(Position.first()).orElseThrow();

    Card moved = compra().moveTo(DOING, later);

    assertTrue(moved.isIn(DOING));
    assertEquals(later, moved.position());
    assertEquals(compra().number(), moved.number());
  }

  @Test
  void rejectsANumberBelowOne() {
    assertThrows(IllegalArgumentException.class,
        () -> Card.create(ID, BOARD, TODO, 0, Position.first(), "Comprar"));
    assertThrows(NullPointerException.class,
        () -> Card.create(ID, BOARD, null, 1, Position.first(), "Comprar"));
  }

  @Test
  void refusesATitleLongerThanTheLimit() {
    String tooLong = "x".repeat(Card.TITLE_MAX_LENGTH + 1);

    BoardError error = assertThrows(BoardError.class,
        () -> Card.create(ID, BOARD, TODO, 1, Position.first(), tooLong));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesADescriptionLongerThanTheLimit() {
    String tooLong = "x".repeat(Card.DESCRIPTION_MAX_LENGTH + 1);
    Card card = compra();

    BoardError error = assertThrows(BoardError.class,
        () -> card.withDescription(tooLong));

    assertEquals(Code.INVALID_INPUT, error.code());
  }
}
