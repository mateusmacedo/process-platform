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
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelAdded;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelRecolored;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelRemoved;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelRenamed;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.Revision;

class BoardLabelCommandsTest {

  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final LabelId FRESH = new LabelId("l-novo");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddBoardLabel addBoardLabel = new AddBoardLabel(
      purchases.grants, purchases.boards, () -> FRESH, CLOCK);
  private final EditBoardLabel editBoardLabel = new EditBoardLabel(
      purchases.grants, purchases.boards, CLOCK);
  private final RemoveBoardLabel removeBoardLabel = new RemoveBoardLabel(
      purchases.grants, purchases.boards, CLOCK);

  @BeforeEach
  void storeTheBoardWithOneLabel() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    Board stored = purchases.boards.get(WORKSPACE, ID);
    purchases.boards.put(new Board(stored.id(), stored.workspace(),
        stored.name(), stored.codePrefix(), stored.rules(),
        stored.doneColumn(),
        new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER))),
        stored.nextNumber(), stored.cardCount(), stored.revision()));
  }

  private AddBoardLabel.Command adding(String name) {
    return new AddBoardLabel.Command(WORKSPACE, ID, name, Color.INFO,
        REQUEST);
  }

  private EditBoardLabel.Command editing(Revision expected,
      Optional<String> name, Optional<Color> color) {
    return new EditBoardLabel.Command(WORKSPACE, ID, URGENT, expected, name,
        color, REQUEST);
  }

  @Test
  void addsTheLabelAtTheEndOfTheCatalog() {
    BoardLabelView view = await(addBoardLabel.execute(adding("Cliente")));

    assertEquals(new Label(FRESH, "Cliente", Color.INFO), view.label());
    assertEquals(SAVED.next(), view.board().revision());
    assertEquals(2, view.board().labels().ordered().size());
    assertEquals(List.of(new BoardLabelAdded(occurrence("b-compras"),
        "l-novo", "Cliente", "info")), purchases.log.facts());
  }

  @Test
  void addsTheLabelAgainWhenTheBoardChangesDuringTheWrite() {
    purchases.boards.interfere(() -> {
      purchases.touchBoard();
      purchases.boards.interfere(() -> {
      });
    });

    BoardLabelView view = await(addBoardLabel.execute(adding("Cliente")));

    assertEquals(new Label(FRESH, "Cliente", Color.INFO), view.label());
    assertEquals(2, purchases.boards.saves());
  }

  @Test
  void refusesANameTakenInTheCatalog() {
    assertFails(Code.CONFLICT, addBoardLabel.execute(adding(" urgente ")));
  }

  @Test
  void refusesToAddWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, addBoardLabel.execute(adding("Cliente")));
  }

  @Test
  void answersNotFoundForABoardOfAnotherWorkspace() {
    assertFails(Code.NOT_FOUND, addBoardLabel.execute(
        new AddBoardLabel.Command(WORKSPACE, new BoardId("b-x"), "Cliente",
            Color.INFO, REQUEST)));
  }

  @Test
  void renamesAndRecolorsTheLabelOverTheRevisionRead() {
    BoardLabelView view = await(editBoardLabel.execute(editing(SAVED,
        Optional.of("Prioridade"), Optional.of(Color.WARNING))));

    assertEquals(new Label(URGENT, "Prioridade", Color.WARNING),
        view.label());
    assertEquals(List.of(
        new BoardLabelRenamed(occurrence("b-compras"), "l-urgente",
            "Prioridade"),
        new BoardLabelRecolored(occurrence("b-compras"), "l-urgente",
            "warning")),
        purchases.log.facts());
  }

  @Test
  void writesNothingWhenTheEditChangesNothing() {
    BoardLabelView view = await(editBoardLabel
        .execute(editing(SAVED, Optional.empty(), Optional.empty())));

    assertEquals(SAVED, view.board().revision());
    assertEquals(0, purchases.boards.saves());
  }

  @Test
  void refusesAnEditOverAnOldRevision() {
    assertFails(Code.PRECONDITION_FAILED, editBoardLabel.execute(
        editing(new Revision(9), Optional.of("Prioridade"), Optional.empty())));
  }

  @Test
  void answersNotFoundForALabelOutsideTheCatalog() {
    assertFails(Code.NOT_FOUND,
        editBoardLabel.execute(new EditBoardLabel.Command(WORKSPACE, ID,
            new LabelId("l-x"), SAVED, Optional.empty(), Optional.empty(),
            REQUEST)));
  }

  @Test
  void removesTheLabelFromTheCatalog() {
    Board board = await(removeBoardLabel.execute(
        new RemoveBoardLabel.Command(WORKSPACE, ID, URGENT, SAVED, REQUEST)));

    assertFalse(board.labels().has(URGENT));
    assertEquals(
        List.of(new BoardLabelRemoved(occurrence("b-compras"), "l-urgente")),
        purchases.log.facts());
  }

  @Test
  void refusesARemovalOverAnOldRevision() {
    assertFails(Code.PRECONDITION_FAILED,
        removeBoardLabel.execute(new RemoveBoardLabel.Command(WORKSPACE, ID,
            URGENT, new Revision(9), REQUEST)));
  }
}
