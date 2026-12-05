package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.DOING;
import static dev.playground.board.core.application.service.PurchasesBoard.DONE;
import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.TODO;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WipLimit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigureColumnTest {

  private static final Optional<WipLimit> THREE = Optional
      .of(new WipLimit(3, true));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ConfigureColumn configureColumn = new ConfigureColumn(
      purchases.grants, purchases.boards, purchases.columns);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static ConfigureColumn.Command change(ColumnId column,
      Optional<String> name, Optional<Integer> index,
      Optional<Optional<WipLimit>> wip, Optional<Boolean> hidden,
      Optional<Boolean> locked) {
    return new ConfigureColumn.Command(WORKSPACE, ID, column, SAVED, name,
        index, wip, hidden, locked);
  }

  private static ConfigureColumn.Command hide(ColumnId column) {
    return change(column, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(true), Optional.empty());
  }

  private static ConfigureColumn.Command moveTo(ColumnId column, int index) {
    return change(column, Optional.empty(), Optional.of(index),
        Optional.empty(), Optional.empty(), Optional.empty());
  }

  private static ConfigureColumn.Command limit(ColumnId column,
      Optional<WipLimit> wip) {
    return change(column, Optional.empty(), Optional.empty(),
        Optional.of(wip), Optional.empty(), Optional.empty());
  }

  private List<String> namesInOrder() {
    List<Column> found = await(purchases.columns.of(WORKSPACE, ID));
    return new BoardColumns(found).ordered().stream().map(Column::name)
        .toList();
  }

  private void store(Column column) {
    purchases.columns.put(WORKSPACE, column);
  }

  @Test
  void renamesLocksAndLimitsOverTheRevisionRead() {
    Column changed = await(configureColumn.execute(change(DOING,
        Optional.of("Em revisão"), Optional.empty(), Optional.of(THREE),
        Optional.empty(), Optional.of(true))));

    assertEquals("Em revisão", changed.name());
    assertEquals(THREE, changed.wip());
    assertTrue(changed.locked());
    assertEquals(SAVED.next(), changed.revision());
  }

  @Test
  void movesTheColumnToTheIndexCountedWithoutIt() {
    await(configureColumn.execute(moveTo(DONE, 0)));

    assertEquals(List.of("Feito", "A fazer", "Fazendo"), namesInOrder());
  }

  @Test
  void movesTheColumnBetweenTwoOthers() {
    await(configureColumn.execute(moveTo(TODO, 1)));

    assertEquals(List.of("Fazendo", "A fazer", "Feito"), namesInOrder());
  }

  @Test
  void movesAnIndexBeyondTheEndToTheLastPlace() {
    await(configureColumn.execute(moveTo(TODO, 9)));

    assertEquals(List.of("Fazendo", "Feito", "A fazer"), namesInOrder());
  }

  @Test
  void removesTheLimitWhenAskedWithoutOne() {
    store(purchases.columns.get(WORKSPACE, DOING).withWip(THREE));

    Column changed = await(
        configureColumn.execute(limit(DOING, Optional.empty())));

    assertEquals(Optional.empty(), changed.wip());
  }

  @Test
  void keepsTheRevisionWhenNothingChanges() {
    Column same = await(configureColumn.execute(change(DOING,
        Optional.of("Fazendo"), Optional.empty(), Optional.empty(),
        Optional.of(false), Optional.empty())));

    assertEquals(SAVED, same.revision());
  }

  @Test
  void hidesAColumnWhileAnotherStaysVisible() {
    Column hidden = await(configureColumn.execute(hide(DOING)));

    assertTrue(hidden.hidden());
  }

  @Test
  void refusesHidingTheLastVisibleColumn() {
    await(configureColumn.execute(hide(TODO)));
    await(configureColumn.execute(hide(DOING)));

    assertFails(Code.CONFLICT, configureColumn.execute(hide(DONE)));
  }

  @Test
  void refusesALimitOnTheDoneColumn() {
    purchases.boards
        .put(PurchasesBoard.stored(0).withDoneColumn(Optional.of(DONE)));

    assertFails(Code.CONFLICT, configureColumn.execute(limit(DONE, THREE)));
  }

  @Test
  void refusesALimitBelowTheCardsAlreadyInTheColumn() {
    Column full = new Column(DOING, ID, "Fazendo",
        purchases.columns.get(WORKSPACE, DOING).position(), Optional.empty(),
        false, false, 5, Optional.empty(), SAVED);
    store(full);

    assertFails(Code.COLUMN_WIP_BELOW_OCCUPANCY,
        configureColumn.execute(limit(DOING, THREE)));
  }

  @Test
  void refusesAStaleRevision() {
    assertFails(Code.PRECONDITION_FAILED,
        configureColumn.execute(new ConfigureColumn.Command(WORKSPACE, ID,
            DOING, Revision.unsaved(), Optional.of("Outra"),
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty())));
  }

  @Test
  void answersNotFoundForAColumnOfAnotherBoard() {
    assertFails(Code.NOT_FOUND,
        configureColumn.execute(hide(new ColumnId("c-elsewhere"))));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, configureColumn.execute(hide(DOING)));
  }
}
