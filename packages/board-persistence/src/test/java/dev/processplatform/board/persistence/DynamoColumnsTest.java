package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WipLimit;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoColumnsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final String PARTITION = "WS#w-1#BOARD#b-1";
  private static final Revision SAVED = new Revision(2);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoColumns columns = new DynamoColumns(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);

  private static Column doing(Optional<WipLimit> wip, int occupancy) {
    return new Column(new ColumnId("c-doing"), BOARD, "Fazendo",
        Position.first(), wip, false, true, occupancy, Optional.empty(), SAVED);
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  private static Change<Column> locked(Column column) {
    return Change.of(column,
        new ColumnFact.ColumnLocked(BY.occurrence(column.id().value())));
  }

  private static Change<Column> removed(Column column) {
    return Change.of(column,
        new ColumnFact.ColumnRemoved(BY.occurrence(column.id().value())));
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
    dynamo.acceptsWrites();
    Change<Column> fresh = Column.create(new ColumnId("c-new"), BOARD,
        "Revisão", Position.first(), BY);

    Column created = await(columns.create(WORKSPACE, fresh, CONTEXT));

    assertEquals(new Revision(1), created.revision());
    assertEquals(3, dynamo.transaction().transactItems().size());
    Map<String, AttributeValue> item = action(0).put().item();
    assertEquals(PARTITION, item.get("pk").s());
    assertEquals("COLUMN#c-new", item.get("sk").s());
    assertEquals("0", item.get("occupancy").n());
    assertFalse(item.containsKey("wipMax"));
    assertEquals("attribute_not_exists(pk)",
        action(0).put().conditionExpression());
    assertEquals("CREATED", action(1).put().item().get("outcome").s());
    assertEquals("column.added.v1",
        action(2).put().item().get("type").s());
  }

  @Test
  void savesTheWholeColumnOverTheRevisionRead() {
    dynamo.acceptsWrites();

    Column saved = await(columns.save(WORKSPACE,
        locked(doing(Optional.of(new WipLimit(4, false)), 1)), CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    Map<String, AttributeValue> item = action(0).put().item();
    assertEquals("4", item.get("wipMax").n());
    assertFalse(item.get("wipStrict").bool());
    assertEquals("3", item.get("revision").n());
    assertTrue(action(0).put().conditionExpression().contains("= :revision"));
    assertEquals(item, action(1).put().item().get("result").m());
    assertEquals("column.locked.v1", action(2).put().item().get("type").s());
    assertEquals("3", action(2).put().item().get("aggregateVersion").n());
  }

  @Test
  void answersTheColumnOfTheSameRequestThatWroteFirst() {
    Column winner = doing(Optional.empty(), 0);
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CHANGED,
        row(ColumnItem.class, ColumnItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    Column saved = await(
        columns.save(WORKSPACE, locked(doing(Optional.empty(), 0)), CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void refusesASaveOverAStaleRevision() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    BoardError error = assertFails(
        columns.save(WORKSPACE, locked(doing(Optional.empty(), 0)), CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = canceled("ThrottlingError",
        NONE, NONE);
    dynamo.refusesWrites(busy);
    Uni<Column> saving = columns.save(WORKSPACE,
        locked(doing(Optional.empty(), 0)), CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(saving));

    assertSame(busy, kept);
  }

  @Test
  void deletesTheColumnOnlyIfUnchangedAndEmpty() {
    dynamo.acceptsWrites();

    await(columns.delete(WORKSPACE, removed(doing(Optional.empty(), 0)),
        Revision.unsaved(), CONTEXT));

    assertEquals("COLUMN#c-doing", action(0).delete().key().get("sk").s());
    assertEquals("#revision = :revision AND #occupancy = :none",
        action(0).delete().conditionExpression());
    assertEquals("BINDINGGENERATION",
        action(1).conditionCheck().key().get("sk").s());
    assertEquals("attribute_not_exists(pk)",
        action(1).conditionCheck().conditionExpression());
    assertEquals("DELETED", action(2).put().item().get("outcome").s());
    assertEquals("column.removed.v1",
        action(3).put().item().get("type").s());
  }

  @Test
  void refusesADeletionWhenTheColumnChanged() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    BoardError error = assertFails(columns.delete(WORKSPACE,
        removed(doing(Optional.empty(), 0)), Revision.unsaved(),
        CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void refusesTheRemovalWhenABindingWasActivatedAfterTheRead() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE, NONE));

    BoardError error = assertFails(columns.delete(WORKSPACE,
        removed(doing(Optional.empty(), 0)), new Revision(2), CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }
}
