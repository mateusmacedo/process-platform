package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRenamed;
import dev.processplatform.board.core.domain.model.BoardFact.CodePrefixChanged;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;

class EditBoardTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final EditBoard editBoard = new EditBoard(purchases.grants,
      purchases.boards, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static EditBoard.Command edit(Revision expected,
      Optional<String> name, Optional<CodePrefix> codePrefix) {
    return new EditBoard.Command(WORKSPACE, ID, expected, name, codePrefix,
        REQUEST);
  }

  @Test
  void renamesAndChangesThePrefixWithOneFactEach() {
    Board edited = await(editBoard.execute(edit(SAVED,
        Optional.of(" Pedidos "), Optional.of(new CodePrefix("PD")))));

    assertEquals("Pedidos", edited.name());
    assertEquals("PD", edited.codePrefix().value());
    assertEquals(SAVED.next(), edited.revision());
    assertEquals(List.of(new BoardRenamed(occurrence("b-compras"), "Pedidos"),
        new CodePrefixChanged(occurrence("b-compras"), "PD")),
        purchases.log.facts());
  }

  @Test
  void handsTheRequestAndTheAuthorToThePort() {
    await(editBoard.execute(
        edit(SAVED, Optional.of("Pedidos"), Optional.empty())));

    assertEquals(List.of(REQUEST.by(Actor.of(FixedGrants.ANA))),
        purchases.log.contexts());
    CommandContext context = purchases.log.contexts().get(0);
    assertEquals("key-1", context.idempotencyKey().value());
  }

  @Test
  void changesOnlyThePrefixWhenTheNameDoesNotCome() {
    Board edited = await(editBoard.execute(
        edit(SAVED, Optional.empty(), Optional.of(new CodePrefix("PD")))));

    assertEquals("Compras", edited.name());
    assertEquals(List.of(new CodePrefixChanged(occurrence("b-compras"), "PD")),
        purchases.log.facts());
  }

  @Test
  void savesNothingWhenNothingChanges() {
    Board same = await(editBoard.execute(edit(SAVED, Optional.of("Compras"),
        Optional.of(CodePrefix.standard()))));

    assertEquals(SAVED, same.revision());
    assertTrue(purchases.log.facts().isEmpty());
    assertEquals(0, purchases.boards.saves());
  }

  @Test
  void refusesAStaleRevision() {
    assertFails(Code.PRECONDITION_FAILED, editBoard.execute(
        edit(new Revision(7), Optional.of("Pedidos"), Optional.empty())));
    assertEquals(0, purchases.boards.saves());
  }

  @Test
  void refusesWhenAnotherRequestSavedBetweenTheReadAndTheWrite() {
    purchases.boards.interfere(purchases::touchBoard);

    assertFails(Code.PRECONDITION_FAILED, editBoard.execute(
        edit(SAVED, Optional.of("Pedidos"), Optional.empty())));
    assertEquals(1, purchases.boards.saves());
  }

  @Test
  void refusesANameTakenByAnotherBoard() {
    purchases.boards.put(new Board(new BoardId("b-vendas"), WORKSPACE,
        "Vendas", CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(),
        1, 0, SAVED));

    assertFails(Code.CONFLICT, editBoard.execute(
        edit(SAVED, Optional.of(" vendas "), Optional.empty())));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, editBoard.execute(
        edit(SAVED, Optional.of("Pedidos"), Optional.empty())));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    assertFails(Code.NOT_FOUND,
        editBoard.execute(new EditBoard.Command(WORKSPACE,
            new BoardId("b-none"), SAVED, Optional.of("Pedidos"),
            Optional.empty(), REQUEST)));
  }
}
