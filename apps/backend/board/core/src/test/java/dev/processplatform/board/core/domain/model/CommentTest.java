package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CommentFact.CommentAdded;
import dev.processplatform.board.core.domain.model.CommentFact.CommentRemoved;

class CommentTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final Authorship BY_ANA = new Authorship(WORKSPACE,
      Actor.of(ANA), NOW);
  private static final CardId CARD = new CardId("card-1");
  private static final CommentId ID = new CommentId("m-1");

  @Test
  void addsTheCommentOfThePersonWithTheFact() {
    Change<Comment> change = Comment.add(ID, CARD, " Pedi orçamento ", BY_ANA);

    assertEquals(new Comment(ID, CARD, ANA, "Pedi orçamento", NOW,
        Revision.unsaved()), change.state());
    assertEquals(List.of(new CommentAdded(BY_ANA.occurrence("m-1"), "card-1")),
        change.facts());
  }

  @Test
  void refusesABlankOrTooLongText() {
    BoardError blank = assertThrows(BoardError.class,
        () -> Comment.add(ID, CARD, "  ", BY_ANA));
    String longText = "x".repeat(Comment.TEXT_MAX_LENGTH + 1);
    BoardError tooLong = assertThrows(BoardError.class,
        () -> Comment.add(ID, CARD, longText, BY_ANA));

    assertEquals(Code.INVALID_INPUT, blank.code());
    assertEquals(Code.INVALID_INPUT, tooLong.code());
  }

  @Test
  void refusesACommentWithoutAPerson() {
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(), NOW);

    assertThrows(IllegalArgumentException.class,
        () -> Comment.add(ID, CARD, "Automático", bySystem));
  }

  @Test
  void letsTheAuthorRemoveTheComment() {
    Comment comment = Comment.add(ID, CARD, "Pedi orçamento", BY_ANA).state();

    Change<Comment> change = comment.remove(BY_ANA);

    assertEquals(comment, change.state());
    assertEquals(
        List.of(new CommentRemoved(BY_ANA.occurrence("m-1"), "card-1")),
        change.facts());
  }

  @Test
  void refusesTheRemovalByAnotherPersonOrTheSystem() {
    Comment comment = Comment.add(ID, CARD, "Pedi orçamento", BY_ANA).state();
    Authorship byBia = new Authorship(WORKSPACE,
        Actor.of(new PersonId("p-bia")), NOW);
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(), NOW);

    BoardError other = assertThrows(BoardError.class,
        () -> comment.remove(byBia));
    BoardError system = assertThrows(BoardError.class,
        () -> comment.remove(bySystem));

    assertEquals(Code.FORBIDDEN, other.code());
    assertEquals(Code.FORBIDDEN, system.code());
  }
}
