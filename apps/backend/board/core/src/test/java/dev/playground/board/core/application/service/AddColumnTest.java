package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import java.util.List;
import org.junit.jupiter.api.Test;

class AddColumnTest {

  private static final ColumnId NEW_ID = new ColumnId("c-new");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddColumn addColumn = new AddColumn(purchases.grants,
      purchases.boards, purchases.columns, () -> NEW_ID);

  private List<String> namesInOrder() {
    List<Column> found = await(purchases.columns.of(WORKSPACE, ID));
    return new BoardColumns(found).ordered().stream().map(Column::name)
        .toList();
  }

  @Test
  void addsTheColumnAtTheEndOfTheBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    Column added = await(addColumn
        .execute(new AddColumn.Command(WORKSPACE, ID, " Revisão ")));

    assertEquals(NEW_ID, added.id());
    assertEquals("Revisão", added.name());
    assertEquals(new Revision(1), added.revision());
    assertEquals(List.of("A fazer", "Fazendo", "Feito", "Revisão"),
        namesInOrder());
  }

  @Test
  void startsTheFirstColumnOfAnEmptyBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    AddColumn onEmpty = new AddColumn(purchases.grants, purchases.boards,
        new InMemoryColumns(), () -> NEW_ID);

    Column added = await(
        onEmpty.execute(new AddColumn.Command(WORKSPACE, ID, "A fazer")));

    assertEquals(Position.first(), added.position());
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.CREATE, BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN, addColumn
        .execute(new AddColumn.Command(WORKSPACE, ID, "Revisão")));

    assertNull(purchases.columns.get(WORKSPACE, NEW_ID));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, addColumn.execute(new AddColumn.Command(
        WORKSPACE, new BoardId("b-unknown"), "Revisão")));
  }

  @Test
  void refusesABlankName() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.INVALID_INPUT,
        addColumn.execute(new AddColumn.Command(WORKSPACE, ID, " ")));
  }
}
