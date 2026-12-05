package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WipLimit;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConfigureBoardTest {

  private static final BoardRules WAITS_BLOCKERS = new BoardRules(
      Set.of(BoardRule.DONE_WAITS_BLOCKERS));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ConfigureBoard configureBoard = new ConfigureBoard(
      purchases.grants, purchases.boards, purchases.columns);

  private static ConfigureBoard.Command rename(Revision expected,
      String name) {
    return new ConfigureBoard.Command(WORKSPACE, ID, expected,
        Optional.of(name), Optional.empty(), Optional.empty(),
        Optional.empty());
  }

  private static ConfigureBoard.Command done(Optional<ColumnId> column) {
    return new ConfigureBoard.Command(WORKSPACE, ID, SAVED, Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.of(column));
  }

  @Test
  void changesNamePrefixAndRulesOverTheRevisionThatWasRead() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    Board changed = await(configureBoard.execute(new ConfigureBoard.Command(
        WORKSPACE, ID, SAVED, Optional.of("Compras e contratos"),
        Optional.of(new CodePrefix("CC")), Optional.of(WAITS_BLOCKERS),
        Optional.empty())));

    assertEquals("Compras e contratos", changed.name());
    assertEquals(new CodePrefix("CC"), changed.codePrefix());
    assertEquals(WAITS_BLOCKERS, changed.rules());
    assertEquals(SAVED.next(), changed.revision());
    assertEquals(changed, await(purchases.boards.find(WORKSPACE, ID)));
  }

  @Test
  void keepsTheRevisionWhenNothingChanges() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    Board same = await(configureBoard.execute(rename(SAVED, " Compras ")));

    assertEquals(SAVED, same.revision());
  }

  @Test
  void refusesAStaleRevision() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.PRECONDITION_FAILED,
        configureBoard.execute(rename(Revision.unsaved(), "Vendas")));
  }

  @Test
  void refusesANameTakenByAnotherBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.boards.put(Board.create(new BoardId("b-vendas"), WORKSPACE,
        "Vendas", CodePrefix.standard()));

    assertFails(Code.CONFLICT,
        configureBoard.execute(rename(SAVED, "VENDAS")));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.CREATE, BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN,
        configureBoard.execute(rename(SAVED, "Vendas")));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, configureBoard.execute(
        new ConfigureBoard.Command(WORKSPACE, new BoardId("b-unknown"), SAVED,
            Optional.of("Vendas"), Optional.empty(), Optional.empty(),
            Optional.empty())));
  }

  @Test
  void choosesTheDoneColumnAmongTheColumnsOfTheBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    Board changed = await(
        configureBoard.execute(done(Optional.of(PurchasesBoard.DONE))));

    assertEquals(Optional.of(PurchasesBoard.DONE), changed.doneColumn());
  }

  @Test
  void leavesTheBoardWithoutDoneColumn() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.boards.put(PurchasesBoard.stored(0)
        .withDoneColumn(Optional.of(PurchasesBoard.DONE)));

    Board changed = await(configureBoard.execute(done(Optional.empty())));

    assertEquals(Optional.empty(), changed.doneColumn());
  }

  @Test
  void refusesADoneColumnFromAnotherBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.INVALID_INPUT, configureBoard
        .execute(done(Optional.of(new ColumnId("c-elsewhere")))));
  }

  @Test
  void refusesADoneColumnThatHasACardLimit() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    Column limited = purchases.columns.get(WORKSPACE, PurchasesBoard.DONE)
        .withWip(Optional.of(new WipLimit(3, true)));
    purchases.columns.put(WORKSPACE, limited);

    assertFails(Code.CONFLICT, configureBoard
        .execute(done(Optional.of(PurchasesBoard.DONE))));
  }
}
