package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;

class DoneEntryTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Column DONE_COLUMN = new Column(DONE, BOARD, "Feito",
      Position.first(), Optional.empty(), false, false, 0, Optional.empty(),
      new Revision(1));

  private static Board board(BoardRule... rules) {
    return new Board(BOARD, new WorkspaceId("w-1"), "Compras",
        CodePrefix.standard(), new BoardRules(Set.of(rules)),
        Optional.of(DONE), BoardLabels.none(), 1, 0, new Revision(1));
  }

  private static Card card(String id, String title, ColumnId column,
      List<CardId> blockers, ChildCounts children) {
    return new Card(new CardId(id), BOARD, column, 1, Position.first(), title,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        blockers, children, 0, new Revision(1));
  }

  private static Card card(String id, String title, ColumnId column) {
    return card(id, title, column, List.of(), ChildCounts.none());
  }

  @Test
  void entersOnlyFromAnotherColumnIntoTheDoneColumn() {
    Board board = board();

    assertTrue(DoneEntry.enters(board, card("card-1", "Mudança", TODO), DONE));
    assertFalse(
        DoneEntry.enters(board, card("card-1", "Mudança", DONE), DONE));
    assertFalse(
        DoneEntry.enters(board, card("card-1", "Mudança", DONE), TODO));
  }

  @Test
  void refusesTheParentWithChildrenOutsideTheDoneColumn() {
    ChildCounts one = ChildCounts.none().entered(TODO).entered(DONE);
    ChildCounts two = one.entered(TODO);
    DoneEntry single = new DoneEntry(board(BoardRule.PARENT_WAITS_CHILDREN),
        DONE_COLUMN, card("card-1", "Mudança", TODO, List.of(), one));
    DoneEntry many = new DoneEntry(board(BoardRule.PARENT_WAITS_CHILDREN),
        DONE_COLUMN, card("card-1", "Mudança", TODO, List.of(), two));

    BoardError first = assertThrows(BoardError.class,
        () -> single.require(List.of()));
    BoardError second = assertThrows(BoardError.class,
        () -> many.require(List.of()));

    assertEquals(Code.CARD_BLOCKED, first.code());
    assertEquals("O cartão Mudança tem 1 filho fora de Feito: conclua os"
        + " filhos antes de levar o cartão para lá.", first.getMessage());
    assertEquals("O cartão Mudança tem 2 filhos fora de Feito: conclua os"
        + " filhos antes de levar o cartão para lá.", second.getMessage());
  }

  @Test
  void letsTheParentInWithEveryChildDoneOrWithoutTheRule() {
    ChildCounts done = ChildCounts.none().entered(DONE);
    ChildCounts pending = ChildCounts.none().entered(TODO);

    assertDoesNotThrow(
        () -> new DoneEntry(board(BoardRule.PARENT_WAITS_CHILDREN),
            DONE_COLUMN, card("card-1", "Mudança", TODO, List.of(), done))
            .require(List.of()));
    assertDoesNotThrow(() -> new DoneEntry(board(), DONE_COLUMN,
        card("card-1", "Mudança", TODO, List.of(), pending))
        .require(List.of()));
  }

  @Test
  void refusesTheCardWithBlockersOutsideTheDoneColumn() {
    Card boxes = card("card-2", "Caixas", TODO);
    Card truck = card("card-3", "Caminhão", TODO);
    Card keys = card("card-4", "Chaves", DONE);
    Card stranger = card("card-5", "Estranho", TODO);
    DoneEntry entry = new DoneEntry(board(BoardRule.DONE_WAITS_BLOCKERS),
        DONE_COLUMN, card("card-1", "Mudança", TODO,
            List.of(boxes.id(), truck.id(), keys.id()), ChildCounts.none()));

    List<Card> related = List.of(boxes, truck, keys, stranger);
    BoardError refused = assertThrows(BoardError.class,
        () -> entry.require(related));

    assertTrue(entry.readsBlockers());
    assertEquals(Code.CARD_BLOCKED, refused.code());
    assertEquals("O cartão Mudança está bloqueado por Caixas, Caminhão:"
        + " conclua o que o bloqueia antes de levar o cartão para Feito.",
        refused.getMessage());
  }

  @Test
  void letsTheCardInWithItsBlockersDoneOrWithoutTheRule() {
    Card keys = card("card-4", "Chaves", DONE);
    Card boxes = card("card-2", "Caixas", TODO);
    Card blocked = card("card-1", "Mudança", TODO,
        List.of(keys.id(), boxes.id()), ChildCounts.none());

    assertDoesNotThrow(() -> new DoneEntry(
        board(BoardRule.DONE_WAITS_BLOCKERS), DONE_COLUMN, blocked)
        .require(List.of(keys)));
    DoneEntry ruleOff = new DoneEntry(board(), DONE_COLUMN, blocked);
    assertFalse(ruleOff.readsBlockers());
    assertDoesNotThrow(() -> ruleOff.require(List.of(boxes)));
    assertFalse(new DoneEntry(board(BoardRule.DONE_WAITS_BLOCKERS),
        DONE_COLUMN, card("card-1", "Mudança", TODO)).readsBlockers());
  }

  @Test
  void checksTheChildrenBeforeTheBlockers() {
    Card boxes = card("card-2", "Caixas", TODO);
    DoneEntry entry = new DoneEntry(
        board(BoardRule.PARENT_WAITS_CHILDREN, BoardRule.DONE_WAITS_BLOCKERS),
        DONE_COLUMN, card("card-1", "Mudança", TODO, List.of(boxes.id()),
            ChildCounts.none().entered(TODO)));

    List<Card> related = List.of(boxes);
    BoardError refused = assertThrows(BoardError.class,
        () -> entry.require(related));

    assertTrue(refused.getMessage().contains("filho"));
  }

  @Test
  void letsTheCardInWhenTheBlockerOutsideTheDoneColumnIsArchived() {
    Card boxes = card("card-2", "Caixas", TODO);
    Card archived = CardArchiving.archiveWith(boxes, boxes,
        new Authorship(new WorkspaceId("w-1"), Actor.of(new PersonId("p-ana")),
            Instant.parse("2026-12-05T12:00:00Z")))
        .state();
    Card blocked = card("card-1", "Mudança", TODO, List.of(boxes.id()),
        ChildCounts.none());

    assertDoesNotThrow(() -> new DoneEntry(
        board(BoardRule.DONE_WAITS_BLOCKERS), DONE_COLUMN, blocked)
        .require(List.of(archived)));
  }
}
