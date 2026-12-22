package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelAdded;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelRecolored;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelRemoved;
import dev.processplatform.board.core.domain.model.BoardFact.BoardLabelRenamed;

class BoardLabelsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final LabelId LATER = new LabelId("l-depois");

  private static Board board(BoardLabels labels) {
    return new Board(new BoardId("b-1"), WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(), labels, 3,
        2, new Revision(4));
  }

  private static BoardLabels urgentAndLater() {
    return new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER),
        new Label(LATER, "Depois", Color.SECONDARY)));
  }

  private static void assertFails(Code code, Runnable action) {
    BoardError error = assertThrows(BoardError.class, action::run);
    assertEquals(code, error.code());
  }

  @Test
  void addsTheLabelAtTheEndOfTheCatalogWithTheFact() {
    Change<Board> change = board(urgentAndLater())
        .addLabel(new LabelId("l-novo"), " Cliente ", Color.INFO, BY);

    List<Label> labels = change.state().labels().ordered();
    assertEquals(3, labels.size());
    assertEquals(new Label(new LabelId("l-novo"), "Cliente", Color.INFO),
        labels.get(2));
    assertEquals(List.of(new BoardLabelAdded(BY.occurrence("b-1"), "l-novo",
        "Cliente", "info")), change.facts());
  }

  @Test
  void refusesANameTakenWithoutCountingCaseAndAccents() {
    Board board = board(new BoardLabels(
        List.of(new Label(URGENT, "Atenção", Color.DANGER))));

    assertFails(Code.CONFLICT, () -> board.addLabel(new LabelId("l-x"),
        " atencao ", Color.INFO, BY));
  }

  @Test
  void refusesMoreLabelsThanTheCatalogHolds() {
    List<Label> full = new ArrayList<>();
    for (int index = 0; index < BoardLabels.MAX_LABELS; index++) {
      full.add(new Label(new LabelId("l-" + index), "Etiqueta " + index,
          Color.INFO));
    }
    Board board = board(new BoardLabels(full));

    assertFails(Code.CONFLICT, () -> board.addLabel(new LabelId("l-x"),
        "Mais uma", Color.INFO, BY));
  }

  @Test
  void refusesABlankOrTooLongName() {
    Board board = board(BoardLabels.none());

    assertFails(Code.INVALID_INPUT,
        () -> board.addLabel(new LabelId("l-x"), "  ", Color.INFO, BY));
    assertFails(Code.INVALID_INPUT,
        () -> board.addLabel(new LabelId("l-x"),
            "x".repeat(Label.NAME_MAX_LENGTH + 1), Color.INFO, BY));
  }

  @Test
  void renamesTheLabelInItsPlace() {
    Change<Board> change = board(urgentAndLater()).renameLabel(URGENT,
        "Prioridade", BY);

    assertEquals(new Label(URGENT, "Prioridade", Color.DANGER),
        change.state().labels().ordered().get(0));
    assertEquals(List.of(new BoardLabelRenamed(BY.occurrence("b-1"),
        "l-urgente", "Prioridade")), change.facts());
  }

  @Test
  void renamesTheLabelToTheSameNameWithAnotherCase() {
    Change<Board> change = board(urgentAndLater()).renameLabel(URGENT,
        "URGENTE", BY);

    assertEquals("URGENTE", change.state().labels().require(URGENT).name());
  }

  @Test
  void keepsTheLabelWhenTheNameDoesNotChange() {
    Board board = board(urgentAndLater());

    Change<Board> change = board.renameLabel(URGENT, " Urgente ", BY);

    assertTrue(change.isEmpty());
    assertEquals(board, change.state());
  }

  @Test
  void refusesARenameToTheNameOfAnotherLabel() {
    Board board = board(urgentAndLater());

    assertFails(Code.CONFLICT,
        () -> board.renameLabel(URGENT, "depois", BY));
  }

  @Test
  void recolorsTheLabelOrKeepsTheSameColor() {
    Board board = board(urgentAndLater());

    Change<Board> recolored = board.recolorLabel(LATER, Color.SUCCESS, BY);
    Change<Board> same = board.recolorLabel(LATER, Color.SECONDARY, BY);

    assertEquals(Color.SUCCESS,
        recolored.state().labels().require(LATER).color());
    assertEquals(List.of(new BoardLabelRecolored(BY.occurrence("b-1"),
        "l-depois", "success")), recolored.facts());
    assertTrue(same.isEmpty());
  }

  @Test
  void removesTheLabelFromTheCatalog() {
    Change<Board> change = board(urgentAndLater()).removeLabel(URGENT, BY);

    assertFalse(change.state().labels().has(URGENT));
    assertEquals(List.of(new Label(LATER, "Depois", Color.SECONDARY)),
        change.state().labels().ordered());
    assertEquals(
        List.of(new BoardLabelRemoved(BY.occurrence("b-1"), "l-urgente")),
        change.facts());
  }

  @Test
  void answersNotFoundForALabelOutsideTheCatalog() {
    Board board = board(urgentAndLater());
    LabelId unknown = new LabelId("l-x");

    assertFails(Code.NOT_FOUND, () -> board.renameLabel(unknown, "X", BY));
    assertFails(Code.NOT_FOUND,
        () -> board.recolorLabel(unknown, Color.INFO, BY));
    assertFails(Code.NOT_FOUND, () -> board.removeLabel(unknown, BY));
  }

  @Test
  void findsTheLabelByTheNameWithoutCountingCaseAndAccents() {
    BoardLabels labels = new BoardLabels(
        List.of(new Label(URGENT, "Atenção", Color.DANGER)));

    assertEquals(Optional.of(URGENT),
        labels.named(" ATENCAO ").map(Label::id));
    assertEquals(Optional.empty(), labels.named("Depois"));
  }

  @Test
  void keepsTheCatalogInTheOtherChangesOfTheBoard() {
    Board board = board(urgentAndLater());

    assertEquals(urgentAndLater(),
        board.rename("Pedidos", BY).state().labels());
    assertEquals(urgentAndLater(), board.numberNextCard().board().labels());
  }
}
