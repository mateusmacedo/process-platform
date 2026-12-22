package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.columnTarget;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRepositioned;
import dev.processplatform.board.core.domain.model.ColumnId;

class RepositionColumnTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final RepositionColumn repositionColumn = new RepositionColumn(
      purchases.grants, purchases.boards, purchases.columns, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private Column moveTo(ColumnId column, int index) {
    return await(repositionColumn.execute(new RepositionColumn.Command(
        columnTarget(column, Optional.empty()), index)));
  }

  private List<String> namesInOrder() {
    List<Column> found = await(purchases.columns.of(WORKSPACE, ID));
    return new BoardColumns(found).ordered().stream().map(Column::name)
        .toList();
  }

  @Test
  void movesTheColumnToTheIndexCountedWithoutItWithTheFact() {
    Column moved = moveTo(DONE, 0);

    assertEquals(List.of("Feito", "A fazer", "Fazendo"), namesInOrder());
    assertEquals(List.of(new ColumnRepositioned(occurrence("c-done"),
        moved.position().value())), purchases.log.facts());
  }

  @Test
  void movesTheColumnBetweenTwoOthers() {
    moveTo(TODO, 1);

    assertEquals(List.of("Fazendo", "A fazer", "Feito"), namesInOrder());
  }

  @Test
  void movesAnIndexBeyondTheEndToTheLastPlace() {
    moveTo(TODO, 9);

    assertEquals(List.of("Fazendo", "Feito", "A fazer"), namesInOrder());
  }

  @Test
  void keepsTheColumnWhereItIsWithoutSaving() {
    Column same = moveTo(DONE, 2);

    assertEquals(SAVED, same.revision());
    assertTrue(purchases.log.facts().isEmpty());
  }
}
