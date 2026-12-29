package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Comments;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoCommentsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final CardId CARD = new CardId("card-1");
  private static final CommentId ID = new CommentId("m-1");
  private static final String SORT = "COMMENT#2026-12-05T12:00:00.000000000Z#m-1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoComments comments = new DynamoComments(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static Comment stored() {
    return new Comment(ID, CARD, new PersonId("p-ana"), "Pedi orçamento", NOW,
        new Revision(1));
  }

  private static Map<String, AttributeValue> storedRow() {
    return row(CommentItem.class,
        CommentItem.of(WORKSPACE, stored(), new Revision(1)));
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void findsTheCommentOfTheCardByItsId() {
    dynamo.queryPages(QueryResponse.builder().items(List.of(storedRow()))
        .build());

    assertEquals(stored(), await(comments.find(WORKSPACE, CARD, ID)));
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertEquals("#commentId = :commentId", sent.filterExpression());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("COMMENT#")));
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("WS#w-1#CARD#card-1")));
  }

  @Test
  void answersNothingForACommentThatIsNotThere() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    assertNull(await(comments.find(WORKSPACE, CARD, ID)));
  }

  @Test
  void listsAPageOfCommentsWithTheCursorOfTheNext() {
    Map<String, AttributeValue> last = Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#card-1"), "sk",
        AttributeValue.fromS(SORT));
    dynamo.queryPages(QueryResponse.builder().items(List.of(storedRow()))
        .lastEvaluatedKey(last).build());

    Comments.Results page = await(comments.list(WORKSPACE,
        new Comments.Listing(CARD, null, 20)));

    assertEquals(List.of(stored()), page.comments());
    assertEquals(SORT, CommentsCursor.decode(WORKSPACE, CARD,
        page.nextCursor()).orElseThrow().get("sk").s());
    assertEquals(20, dynamo.queries().get(0).limit());
    assertFalse(dynamo.queries().get(0).hasExclusiveStartKey());
  }

  @Test
  void continuesFromTheCursorAndEndsWithoutOne() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());
    String cursor = CommentsCursor.encode(Map.of("sk",
        AttributeValue.fromS(SORT)));

    Comments.Results page = await(comments.list(WORKSPACE,
        new Comments.Listing(CARD, cursor, 20)));

    assertNull(page.nextCursor());
    assertEquals(SORT,
        dynamo.queries().get(0).exclusiveStartKey().get("sk").s());
  }

  @Test
  void refusesACursorItDidNotGive() {
    BoardError notBase64 = assertThrows(BoardError.class,
        () -> CommentsCursor.decode(WORKSPACE, CARD, "%%%"));
    String otherItem = CommentsCursor.encode(Map.of("sk",
        AttributeValue.fromS("CARD")));
    BoardError notAComment = assertThrows(BoardError.class,
        () -> CommentsCursor.decode(WORKSPACE, CARD, otherItem));
    String bare = CommentsCursor.encode(Map.of("sk",
        AttributeValue.fromS("COMMENT#")));
    BoardError empty = assertThrows(BoardError.class,
        () -> CommentsCursor.decode(WORKSPACE, CARD, bare));

    assertEquals(Code.INVALID_INPUT, notBase64.code());
    assertEquals(Code.INVALID_INPUT, notAComment.code());
    assertEquals(Code.INVALID_INPUT, empty.code());
    assertTrue(CommentsCursor.decode(WORKSPACE, CARD, " ").isEmpty());
    assertNull(CommentsCursor.encode(Map.of()));
  }

  @Test
  void createsTheCommentInThePartitionOfTheCardWithoutHistory() {
    dynamo.acceptsWrites();
    Comment fresh = new Comment(ID, CARD, new PersonId("p-ana"),
        "Pedi orçamento", NOW, Revision.unsaved());

    Comment created = await(comments.create(WORKSPACE,
        Comment.add(ID, CARD, "Pedi orçamento", MockedDynamo.by(WORKSPACE)),
        CONTEXT));

    assertEquals(new Comment(fresh.id(), fresh.card(), fresh.author(),
        fresh.text(), fresh.createdAt(), new Revision(1)), created);
    Map<String, AttributeValue> item = action(0).put().item();
    assertEquals("WS#w-1#CARD#card-1", item.get("pk").s());
    assertEquals(SORT, item.get("sk").s());
    assertEquals("p-ana", item.get("authorId").s());
    assertEquals("attribute_not_exists(pk)",
        action(0).put().conditionExpression());
    assertEquals("comment.added.v1", action(2).put().item().get("type").s());
    assertEquals(3, dynamo.transaction().transactItems().size());
  }

  @Test
  void answersTheCommentOfTheSameRequestThatWroteFirst() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CREATED,
        storedRow(), NOW.plusSeconds(60)));

    Comment created = await(comments.create(WORKSPACE,
        Comment.add(new CommentId("m-2"), CARD, "Outro",
            MockedDynamo.by(WORKSPACE)),
        CONTEXT));

    assertEquals(stored(), created);
  }

  @Test
  void removesTheCommentThatIsStillThere() {
    dynamo.acceptsWrites();

    await(comments.delete(WORKSPACE,
        stored().remove(MockedDynamo.by(WORKSPACE)), CONTEXT));

    assertEquals(SORT, action(0).delete().key().get("sk").s());
    assertEquals("attribute_exists(pk)",
        action(0).delete().conditionExpression());
    assertEquals("DELETED", action(1).put().item().get("outcome").s());
    assertEquals("2", action(2).put().item().get("aggregateVersion").n());
  }

  @Test
  void answersNotFoundWhenTheCommentAlreadyLeft() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    BoardError error = assertFails(comments.delete(WORKSPACE,
        stored().remove(MockedDynamo.by(WORKSPACE)), CONTEXT));

    assertEquals(Code.NOT_FOUND, error.code());
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = canceled("ThrottlingError", NONE,
        NONE);
    dynamo.refusesWrites(busy);
    Uni<Void> deleting = comments.delete(WORKSPACE,
        stored().remove(MockedDynamo.by(WORKSPACE)), CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(deleting));

    assertSame(busy, kept);
  }
}
