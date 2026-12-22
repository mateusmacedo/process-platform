package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoAutomationExecutionsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final AutomationId RULE = new AutomationId("a-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoAutomationExecutions executions = new DynamoAutomationExecutions(
      dynamo.client, CONFIG, dynamo.records(),
      Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void findsTheRunOfTheEventByItsKey() {
    dynamo.queryPages(QueryResponse.builder().items(List.of(row(
        AutomationRunItem.class, AutomationRunItem.of(WORKSPACE, BOARD,
            ran("e-1"), NOW.plusSeconds(60)))))
        .build());

    assertEquals(ran("e-1"),
        await(executions.find(WORKSPACE, BOARD, RULE, "e-1")));
  }

  @Test
  void answersNothingWhenTheEventHasNoRun() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    assertNull(await(executions.find(WORKSPACE, BOARD, RULE, "e-9")));
  }

  @Test
  void recordsTheRunWithItsReceiptInOneTransaction() {
    dynamo.acceptsWrites();

    assertEquals(ran("e-2"),
        await(executions.recordExecution(WORKSPACE, BOARD, ran("e-2"),
            CONTEXT)));

    List<TransactWriteItem> written = dynamo.transaction().transactItems();
    boolean runWritten = written.stream().anyMatch(write -> write.put() != null
        && "AUTORUN#a-1#e-2".equals(write.put().item().get("sk").s()));
    assertEquals(true, runWritten);
  }

  @Test
  void pagesThroughTheRunsWithACursor() {
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(row(AutomationRunItem.class,
            AutomationRunItem.of(WORKSPACE, BOARD, ran("e-1"),
                NOW.plusSeconds(60)))))
            .lastEvaluatedKey(Map.of(
                "pk", AttributeValue.fromS("WS#w-1#BOARD#b-1"),
                "sk", AttributeValue.fromS("AUTORUN#a-1#e-1")))
            .build(),
        QueryResponse.builder().items(List.of(row(AutomationRunItem.class,
            AutomationRunItem.of(WORKSPACE, BOARD, ran("e-2"),
                NOW.plusSeconds(60)))))
            .build());

    DynamoAutomationExecutions.Page first = page(null);
    assertEquals(List.of(ran("e-1")), first.executions());
    assertNotNull(first.next());

    DynamoAutomationExecutions.Page last = page(first.next());
    assertEquals(List.of(ran("e-2")), last.executions());
    assertNull(last.next());
  }

  @Test
  void refusesACursorOfAnotherAutomation() {
    String foreign = Base64.getUrlEncoder().withoutPadding().encodeToString(
        "AUTORUN#a-2#e-1".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    assertThrows(BoardError.class, () -> page(foreign));
  }

  @Test
  void refusesAMalformedCursor() {
    assertThrows(BoardError.class, () -> page("%%%"));
  }

  private DynamoAutomationExecutions.Page page(String cursor) {
    return await(executions.of(WORKSPACE, BOARD, RULE, cursor, 50));
  }

  @Test
  void readsTheReceiptWhoseResultIsARecordedExecution() {
    Map<String, AttributeValue> image = DynamoAutomationExecutions.RUN_SCHEMA
        .itemToMap(AutomationRunItem.of(WORKSPACE, BOARD, ran("e-3"),
            NOW.plusSeconds(60)), true);

    Receipt receipt = ReceiptItem.toReceipt(ReceiptItem.of(WORKSPACE, CONTEXT,
        Outcome.EXECUTED, image, NOW.plusSeconds(60)));

    assertEquals(Outcome.EXECUTED, receipt.outcome());
    assertEquals(ran("e-3"), receipt.result());
  }

  @Test
  void refusesAReceiptWhoseResultIsOfAnUnknownKind() {
    Map<String, AttributeValue> image = Map.of("pk",
        AttributeValue.builder().s("WS#w-1#BOARD#b-1").build(), "sk",
        AttributeValue.builder().s("OTHER#x").build());
    Map<String, AttributeValue> item = ReceiptItem.of(WORKSPACE, CONTEXT,
        Outcome.CREATED, image, NOW.plusSeconds(60));

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> ReceiptItem.toReceipt(item));

    assertEquals("resultado de recibo de um tipo desconhecido: OTHER#x",
        failure.getMessage());
  }

  private static AutomationExecution ran(String eventId) {
    return AutomationExecution.ran(RULE, eventId, "card.moved", 1, NOW, List.of(
        new ActionResult(0, "move_card", ActionOutcome.APPLIED,
            Optional.empty()),
        new ActionResult(1, "set_field", ActionOutcome.FAILED,
            Optional.of("O valor não serve ao tipo deste campo."))));
  }
}
