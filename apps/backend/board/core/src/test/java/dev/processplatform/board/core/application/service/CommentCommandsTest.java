package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentFact.CommentAdded;
import dev.processplatform.board.core.domain.model.CommentFact.CommentRemoved;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.port.out.Comments;

class CommentCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final CardId UNKNOWN = new CardId("card-x");

  private final AtomicInteger ids = new AtomicInteger();
  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryComments comments = new InMemoryComments(
      purchases.log);
  private final AddComment addComment = new AddComment(purchases.grants,
      purchases.cards, comments,
      () -> new CommentId("m-" + ids.incrementAndGet()), CLOCK);
  private final ListComments listComments = new ListComments(purchases.grants,
      purchases.cards, comments);
  private final RemoveComment removeComment = new RemoveComment(
      purchases.grants, purchases.cards, comments, CLOCK);

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private Comment add(String text) {
    return await(addComment
        .execute(new AddComment.Command(WORKSPACE, COFFEE, text, REQUEST)));
  }

  @Test
  void addsTheCommentOfThePerson() {
    Comment comment = add(" Pedi orçamento ");

    assertEquals(new Comment(new CommentId("m-1"), COFFEE, FixedGrants.ANA,
        "Pedi orçamento", NOW, new Revision(1)), comment);
    assertEquals(List.of(new CommentAdded(occurrence("m-1"), "card-7")),
        purchases.log.facts());
  }

  @Test
  void refusesToCommentWithoutTheUpdatePermissionOrOnAnUnknownCard() {
    assertFails(Code.NOT_FOUND, addComment.execute(
        new AddComment.Command(WORKSPACE, UNKNOWN, "Oi", REQUEST)));

    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, addComment.execute(
        new AddComment.Command(WORKSPACE, COFFEE, "Oi", REQUEST)));
  }

  @Test
  void listsTheCommentsFromTheOldestPageByPage() {
    for (int index = 1; index <= ListComments.PAGE_SIZE + 1; index++) {
      comments.put(WORKSPACE, new Comment(new CommentId("m-" + index),
          COFFEE, FixedGrants.ANA, "Comentário " + index,
          NOW.plusSeconds(index), new Revision(1)));
    }

    Comments.Results first = await(listComments
        .execute(new ListComments.Command(WORKSPACE, COFFEE, null)));
    Comments.Results second = await(listComments.execute(
        new ListComments.Command(WORKSPACE, COFFEE, first.nextCursor())));

    assertEquals(ListComments.PAGE_SIZE, first.comments().size());
    assertEquals("m-1", first.comments().get(0).id().value());
    assertEquals(List.of("m-21"),
        second.comments().stream().map(found -> found.id().value()).toList());
    assertNull(second.nextCursor());
  }

  @Test
  void refusesToListWithoutTheReadPermissionOrForAnUnknownCard() {
    assertFails(Code.NOT_FOUND, listComments
        .execute(new ListComments.Command(WORKSPACE, UNKNOWN, null)));

    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN, listComments
        .execute(new ListComments.Command(WORKSPACE, COFFEE, null)));
  }

  @Test
  void letsTheAuthorRemoveTheComment() {
    add("Pedi orçamento");

    await(removeComment.execute(new RemoveComment.Command(WORKSPACE, COFFEE,
        new CommentId("m-1"), new Revision(1), REQUEST)));

    assertNull(comments.get(WORKSPACE, new CommentId("m-1")));
    assertEquals(new CommentRemoved(occurrence("m-1"), "card-7"),
        purchases.log.facts().get(1));
  }

  @Test
  void refusesTheRemovalByAnotherPerson() {
    comments.put(WORKSPACE, new Comment(new CommentId("m-bia"), COFFEE,
        new PersonId("p-bia"), "Da Bia", NOW, new Revision(1)));

    assertFails(Code.FORBIDDEN, removeComment.execute(new RemoveComment.Command(
        WORKSPACE, COFFEE, new CommentId("m-bia"), new Revision(1), REQUEST)));
  }

  @Test
  void answersNotFoundForACommentOfAnotherCardOrAlreadyRemoved() {
    add("Pedi orçamento");
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(new CardId("card-8"),
        TODO, 8, Position.first(), "Pagar"));

    assertFails(Code.NOT_FOUND,
        removeComment.execute(new RemoveComment.Command(WORKSPACE,
            new CardId("card-8"), new CommentId("m-1"), new Revision(1),
            REQUEST)));
    assertFails(Code.NOT_FOUND, removeComment.execute(new RemoveComment.Command(
        WORKSPACE, COFFEE, new CommentId("m-x"), new Revision(1), REQUEST)));
  }

  @Test
  void refusesTheRemovalOfACommentReadInAnotherRevision() {
    add("Pedi orçamento");

    assertFails(Code.PRECONDITION_FAILED, removeComment.execute(
        new RemoveComment.Command(WORKSPACE, COFFEE, new CommentId("m-1"),
            new Revision(7), REQUEST)));
    assertNotNull(comments.get(WORKSPACE, new CommentId("m-1")));
  }
}
