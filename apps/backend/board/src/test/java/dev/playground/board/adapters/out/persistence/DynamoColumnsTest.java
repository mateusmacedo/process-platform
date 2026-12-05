package dev.playground.board.adapters.out.persistence;

import static dev.playground.board.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.board.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WipLimit;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoColumnsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final String PARTITION = "WS#w-1#BOARD#b-1";
  private static final Revision SAVED = new Revision(2);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoColumns columns = new DynamoColumns(dynamo.enhanced,
      MockedDynamo.CONFIG);

  private static Column doing(Optional<WipLimit> wip, int occupancy) {
    return new Column(new ColumnId("c-doing"), BOARD, "Fazendo",
        Position.first(), wip, false, true, occupancy, Optional.empty(), SAVED);
  }

  private void acceptsPuts() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
  }

  private PutItemRequest put() {
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    return sent.getValue();
  }

  private DeleteItemRequest delete() {
    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(dynamo.client).deleteItem(sent.capture());
    return sent.getValue();
  }

  @Test
  void readsTheColumnsOfTheBoardWithAStrongRead() {
    Column limited = doing(Optional.of(new WipLimit(3, true)), 2);
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(row(ColumnItem.class,
            ColumnItem.of(WORKSPACE, limited, SAVED))))
        .build());

    List<Column> found = await(columns.of(WORKSPACE, BOARD));

    assertEquals(List.of(limited), found);
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertTrue(sent.keyConditionExpression().contains("begins_with"));
    assertTrue(sent.expressionAttributeValues().containsValue(
        AttributeValue.fromS("COLUMN#")));
  }

  @Test
  void keepsTheEndOfTheCardsOfTheColumn() {
    Column appended = doing(Optional.empty(), 0).append().column();
    dynamo.queryPages(QueryResponse.builder().items(
        List.of(
            row(ColumnItem.class, ColumnItem.of(WORKSPACE, appended, SAVED))))
        .build());

    assertEquals(List.of(appended), await(columns.of(WORKSPACE, BOARD)));
    assertFalse(row(ColumnItem.class,
        ColumnItem.of(WORKSPACE, doing(Optional.empty(), 0), SAVED))
        .containsKey("cardsEnd"));
  }

  @Test
  void createsTheColumnInThePartitionOfTheBoard() {
    acceptsPuts();
    Column fresh = Column.create(new ColumnId("c-new"), BOARD, "Revisão",
        Position.first());

    Column created = await(columns.create(WORKSPACE, fresh));

    assertEquals(new Revision(1), created.revision());
    Map<String, AttributeValue> item = put().item();
    assertEquals(PARTITION, item.get("pk").s());
    assertEquals("COLUMN#c-new", item.get("sk").s());
    assertEquals("0", item.get("occupancy").n());
    assertFalse(item.containsKey("wipMax"));
    assertEquals("attribute_not_exists(pk)", put().conditionExpression());
  }

  @Test
  void savesTheWholeColumnOverTheRevisionRead() {
    acceptsPuts();

    Column saved = await(columns.save(WORKSPACE,
        doing(Optional.of(new WipLimit(4, false)), 1)));

    assertEquals(SAVED.next(), saved.revision());
    Map<String, AttributeValue> item = put().item();
    assertEquals("4", item.get("wipMax").n());
    assertFalse(item.get("wipStrict").bool());
    assertEquals("3", item.get("revision").n());
    assertTrue(put().conditionExpression().contains("= :revision"));
  }

  @Test
  void refusesASaveOverAStaleRevision() {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("stale")
                .build()));

    BoardError error = assertThrows(BoardError.class, () -> await(
        columns.save(WORKSPACE, doing(Optional.empty(), 0))));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void deletesTheColumnOnlyIfUnchangedAndEmpty() {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(DeleteItemResponse.builder().build()));

    await(columns.delete(WORKSPACE, doing(Optional.empty(), 0)));

    assertEquals("COLUMN#c-doing", delete().key().get("sk").s());
    assertEquals("#revision = :revision AND #occupancy = :none",
        delete().conditionExpression());
  }

  @Test
  void refusesADeletionWhenTheColumnChanged() {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("stale")
                .build()));

    BoardError error = assertThrows(BoardError.class, () -> await(
        columns.delete(WORKSPACE, doing(Optional.empty(), 0))));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }
}
