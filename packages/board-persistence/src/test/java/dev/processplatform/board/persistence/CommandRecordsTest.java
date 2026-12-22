package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CardFact;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class CommandRecordsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);
  private static final Map<String, AttributeValue> IMAGE = Map.of("pk",
      AttributeValue.fromS("WS#w-1#BOARD#b-1"), "sk",
      AttributeValue.fromS("BOARD"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final CommandRecords records = dynamo.records();

  private static TransactWriteItem aggregate() {
    return BoardTable.put("board-test", IMAGE, BoardTable.ABSENT);
  }

  private static CommandRecords.Written written(Outcome outcome,
      Map<String, AttributeValue> image, DomainFact... facts) {
    return new CommandRecords.Written(WORKSPACE, CONTEXT, List.of(facts),
        new Revision(4), outcome, image);
  }

  private static DomainFact renamed() {
    return new BoardFact.BoardRenamed(BY.occurrence("b-1"), "Vendas");
  }

  private static DomainFact retitled(Authorship by) {
    return new CardFact.CardRetitled(by.occurrence("k-1"), "Comprar papel");
  }

  private Map<String, AttributeValue> item(int index) {
    return dynamo.transaction().transactItems().get(index).put().item();
  }

  private void receiptStored(String requestHash) {
    dynamo.reads(ReceiptItem.of(WORKSPACE,
        new CommandContext(MockedDynamo.ANA, new IdempotencyKey("key-1"),
            requestHash, "req-0"),
        Outcome.CHANGED, MockedDynamo.row(BoardItem.class, storedBoard()),
        MockedDynamo.NOW.plusSeconds(60)));
  }

  private static BoardItem storedBoard() {
    return BoardItem.of(new Board(new BoardId("b-1"), WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 1, 0,
        new Revision(2)), new Revision(2));
  }

  @Test
  void writesTheReceiptAfterTheAggregateWithTheConditionOfBeingAbsent() {
    dynamo.acceptsWrites();

    assertNull(await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, renamed()), canceled -> canceled)));

    TransactWriteItem receipt = dynamo.transaction().transactItems().get(1);
    Map<String, AttributeValue> stored = receipt.put().item();
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1", stored.get("pk").s());
    assertEquals("RECEIPT", stored.get("sk").s());
    assertEquals("hash-1", stored.get("requestHash").s());
    assertEquals("CHANGED", stored.get("outcome").s());
    assertEquals(IMAGE, stored.get("result").m());
    long monthLater = MockedDynamo.NOW.plusSeconds(30 * 24 * 60 * 60)
        .getEpochSecond();
    assertEquals(Long.toString(monthLater), stored.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk) OR #expiresAt <= :now",
        receipt.put().conditionExpression());
    assertEquals(Long.toString(MockedDynamo.NOW.getEpochSecond()),
        receipt.put().expressionAttributeValues().get(":now").n());
  }

  @Test
  void leavesTheResultOutOfTheReceiptOfADeletion() {
    dynamo.acceptsWrites();

    await(records.commit(List.of(aggregate()),
        written(Outcome.DELETED, null,
            new BoardFact.BoardDeleted(BY.occurrence("b-1"))),
        canceled -> canceled));

    assertEquals("DELETED", item(1).get("outcome").s());
    assertFalse(item(1).containsKey("result"));
  }

  @Test
  void writesEachFactToTheOutboxWithTheEnvelope() {
    dynamo.acceptsWrites();

    await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, renamed()), canceled -> canceled));

    assertEquals(3, dynamo.transaction().transactItems().size());
    Map<String, AttributeValue> event = item(2);
    assertEquals("WS#w-1#OUTBOX#event-1", event.get("pk").s());
    assertEquals("EVENT", event.get("sk").s());
    assertEquals("event-1", event.get("eventId").s());
    assertEquals("board.renamed.v1", event.get("type").s());
    assertEquals("w-1", event.get("workspaceId").s());
    assertEquals("b-1", event.get("aggregateId").s());
    assertEquals("4", event.get("aggregateVersion").n());
    assertEquals("p-ana", event.get("actor").s());
    assertEquals("req-1", event.get("correlationId").s());
    assertEquals("key-1", event.get("causationId").s());
    assertEquals("board", event.get("origin").s());
    assertEquals(MockedDynamo.NOW.toString(), event.get("occurredAt").s());
    assertEquals("{\"name\":\"Vendas\"}", event.get("body").s());
    long weekLater = MockedDynamo.NOW.plusSeconds(7 * 24 * 60 * 60)
        .getEpochSecond();
    assertEquals(Long.toString(weekLater), event.get("expiresAt").n());
    assertNull(dynamo.transaction().transactItems().get(2).put()
        .conditionExpression());
  }

  @Test
  void leavesAnInternalFactOutOfThePendingIndex() {
    dynamo.acceptsWrites();

    await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, renamed()), canceled -> canceled));

    assertFalse(item(2).containsKey("gsi3pk"));
    assertFalse(item(2).containsKey("gsi3sk"));
  }

  @Test
  void keepsAMessageWithSchemaInThePendingIndex() {
    dynamo.acceptsWrites();

    await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE,
            new CardFact.CardMoved(BY.occurrence("k-1"), "c-1", "c-2", "a0")),
        canceled -> canceled));

    Map<String, AttributeValue> event = item(2);
    assertEquals("card.moved.v1", event.get("type").s());
    assertEquals("WS#w-1#OUTBOX", event.get("gsi3pk").s());
    assertEquals("2026-12-05T12:00:00.000000000Z#event-1",
        event.get("gsi3sk").s());
  }

  @Test
  void publishesTheExpiredCapacityWaitToTheRun() throws Exception {
    dynamo.acceptsWrites();

    await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE,
            new CardFact.CapacityWaitExpired(BY.occurrence("k-1"), "r-1",
                "Em análise", "col-2")),
        canceled -> canceled));

    Map<String, AttributeValue> event = item(2);
    assertEquals("card.capacity-wait-expired.v1", event.get("type").s());
    assertEquals("WS#w-1#OUTBOX", event.get("gsi3pk").s());
    assertEquals(new ObjectMapper().readTree(
        "{\"runId\":\"r-1\",\"milestone\":\"Em análise\","
            + "\"columnId\":\"col-2\"}"),
        new ObjectMapper()
            .readTree(event.get("body").s()));
  }

  @Test
  void writesTheHistoryOfACardFactInTheCardPartition() {
    dynamo.acceptsWrites();

    await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, retitled(BY)), canceled -> canceled));

    assertEquals(4, dynamo.transaction().transactItems().size());
    Map<String, AttributeValue> history = item(3);
    assertEquals("WS#w-1#CARD#k-1", history.get("pk").s());
    assertEquals("ACTIVITY#2026-12-05T12:00:00.000000000Z#event-1",
        history.get("sk").s());
    assertEquals("event-1", history.get("eventId").s());
    assertEquals("card.retitled.v1", history.get("type").s());
    assertEquals("p-ana", history.get("actor").s());
    assertEquals("req-1", history.get("correlationId").s());
    assertEquals("key-1", history.get("causationId").s());
    assertEquals(MockedDynamo.NOW.toString(), history.get("occurredAt").s());
    assertEquals("{\"title\":\"Comprar papel\"}", history.get("body").s());
    assertFalse(history.containsKey("expiresAt"));
  }

  @Test
  void ordersTheHistoryKeyByTimeEvenWithShorterFractions() {
    dynamo.acceptsWrites();
    Authorship later = new Authorship(WORKSPACE, MockedDynamo.ANA,
        Instant.parse("2026-12-05T12:00:00.5Z"));

    await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, retitled(later)),
        canceled -> canceled));

    assertEquals("ACTIVITY#2026-12-05T12:00:00.500000000Z#event-1",
        item(3).get("sk").s());
  }

  @Test
  void answersTheReceiptOfTheSameRequestThatWroteFirst() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    receiptStored("hash-1");

    Receipt winner = await(records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, renamed()), canceled -> canceled));

    assertEquals(Outcome.CHANGED, winner.outcome());
    assertEquals("Compras",
        winner.result(Board.class)
            .name());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void refusesTheKeyUsedByAnotherRequest() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    receiptStored("hash-other");

    BoardError error = assertThrows(BoardError.class,
        () -> await(records.commit(List.of(aggregate()),
            written(Outcome.CHANGED, IMAGE, renamed()),
            canceled -> canceled)));

    assertEquals(Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void keepsTheCancellationWhenTheReceiptIsGone() {
    TransactionCanceledException refused = canceled(NONE, CONDITION_FAILED,
        NONE);
    dynamo.refusesWrites(refused);
    dynamo.reads(null);
    Uni<Receipt> committing = records.commit(List.of(aggregate()),
        written(Outcome.CHANGED, IMAGE, renamed()), canceled -> canceled);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(committing));

    assertSame(refused, kept);
  }

  @Test
  void treatsATransactionInCourseOnTheAggregateAsAStaleWrite() {
    dynamo.refusesWrites(canceled("TransactionConflict", NONE, NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(records.commit(List.of(aggregate()),
            written(Outcome.CHANGED, IMAGE, renamed()),
            canceled -> canceled)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void treatsATransactionInCourseOnTheReceiptAsAStaleWrite() {
    dynamo.refusesWrites(canceled(NONE, "TransactionConflict", NONE));

    BoardError error = assertThrows(BoardError.class,
        () -> await(records.commit(List.of(aggregate()),
            written(Outcome.CHANGED, IMAGE, renamed()),
            canceled -> canceled)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void translatesARefusalOfTheAggregate() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));
    BoardError stale = BoardError.preconditionFailed("mudou");

    BoardError error = assertThrows(BoardError.class,
        () -> await(records.commit(List.of(aggregate()),
            written(Outcome.CHANGED, IMAGE, renamed()),
            canceled -> stale)));

    assertSame(stale, error);
  }

  @Test
  void leavesTheEmptyOptionalFieldsOutOfTheBody() throws Exception {
    CardFact.RunStartRequested unassigned = new CardFact.RunStartRequested(
        BY.occurrence("card-1"), "run-1", "card-1", "b-1", "review", 2,
        "proc-1", 3, List.of(), "manual", null);
    CardFact.RunStartRequested assigned = new CardFact.RunStartRequested(
        BY.occurrence("card-1"), "run-1", "card-1", "b-1", "review", 2,
        "proc-1", 3, List.of(), "manual", "p-bia");

    assertFalse(new ObjectMapper().readTree(CommandRecords.body(unassigned))
        .has("cardAssignee"));
    assertEquals("p-bia", new ObjectMapper()
        .readTree(CommandRecords.body(assigned)).get("cardAssignee").asText());
  }

  @Test
  void leavesTheOccurrenceOutOfTheBody() {
    assertEquals("{}", CommandRecords
        .body(new BoardFact.DoneColumnCleared(BY.occurrence("b-1"))));
  }
}
