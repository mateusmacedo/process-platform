package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.persistence.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundMessage;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.SenderKey;
import dev.processplatform.outbox.LogContext;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoInboundAcceptancesTest {

  private static final IntegrationId INTEGRATION = new IntegrationId("int-1");
  private static final SenderKey SENDER = new SenderKey("order-1");
  private static final String PARTITION = "WS#w-1#IN#int-1";
  private static final String FINGERPRINT = "fp-1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private DynamoInboundAcceptances adapter;
  private InboundIntake intake;

  @BeforeEach
  void setUp() {
    adapter = new DynamoInboundAcceptances(dynamo.client,
        new TableName("integ"));
    String eventId = InboundMessage.eventIdOf(INTEGRATION, SENDER);
    InboundMessage message = new InboundMessage(eventId,
        "card.create-requested.v1", WORKSPACE, INTEGRATION.value(), "req-1",
        NOW, Map.of("workspaceId", WORKSPACE.value(), "title", "Novo"));
    InboundReception reception = new InboundReception(NOW, SENDER.value(),
        InboundReception.Outcome.ACCEPTED, null, InboundKind.CREATE_CARD,
        "Novo");
    intake = new InboundIntake(WORKSPACE, INTEGRATION, SENDER, FINGERPRINT,
        message, reception);
  }

  @Test
  void writesOutboxReceptionAndSenderKeyInOneTransaction() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));

    InboundAcceptance acceptance = adapter.accept(intake).await()
        .indefinitely();

    ArgumentCaptor<TransactWriteItemsRequest> captor = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo.client).transactWriteItems(captor.capture());
    List<TransactWriteItem> items = captor.getValue().transactItems();
    assertEquals(3, items.size());
    Map<String, AttributeValue> outbox = items.get(0).put().item();
    assertEquals("WS#w-1#OUTBOX#" + intake.message().eventId(),
        outbox.get("pk").s());
    assertEquals("EVENT", outbox.get("sk").s());
    assertEquals("card.create-requested.v1", outbox.get("type").s());
    assertEquals(PARTITION, items.get(1).put().item().get("pk").s());
    assertEquals("REC#",
        items.get(1).put().item().get("sk").s().substring(0, 4));
    assertEquals(PARTITION, items.get(2).put().item().get("pk").s());
    assertEquals("KEY#order-1", items.get(2).put().item().get("sk").s());
    assertEquals(intake.message().eventId(), acceptance.messageId());
    assertEquals(NOW, acceptance.receivedAt());
  }

  @Test
  void replayReturnsTheStoredAcceptanceWhenTheFingerprintMatches() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceledAt(2)));
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            GetItemResponse.builder().item(storedKey(FINGERPRINT)).build()));

    InboundAcceptance replay = adapter.accept(intake).await().indefinitely();

    assertEquals("stored-message", replay.messageId());
    assertEquals(NOW, replay.receivedAt());
  }

  @Test
  void theReplayLeavesALineThatPointsToTheStoredEvent() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceledAt(2)));
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            GetItemResponse.builder().item(storedKey(FINGERPRINT)).build()));

    List<ExtLogRecord> lines = linesDuring(
        () -> adapter.accept(intake).await().indefinitely());

    assertEquals(1, lines.size());
    ExtLogRecord line = lines.get(0);
    assertEquals("Evento externo repetido; nada foi gravado: integração=int-1"
        + " tipo=card.create-requested.v1 eventId=stored-message",
        line.getFormattedMessage());
    assertEquals("w-1", line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals("req-1", line.getMdc(LogContext.OPERATION_ID));
  }

  @Test
  void theFirstAcceptanceIsNotLoggedAsAReplay() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));

    List<ExtLogRecord> lines = linesDuring(
        () -> adapter.accept(intake).await().indefinitely());

    assertEquals(List.of(), lines);
  }

  @Test
  void replayWithAnotherFingerprintIsRefusedAsReused() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceledAt(2)));
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            GetItemResponse.builder().item(storedKey("outra-carga")).build()));

    var pending = adapter.accept(intake);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void refusalWithoutStoredKeyIsNotAnswered() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceledAt(0)));
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            GetItemResponse.builder().build()));

    var pending = adapter.accept(intake);
    assertThrows(TransactionCanceledException.class,
        () -> awaitResult(pending));
  }

  @Test
  void disputedTransactionFailsForTheCallerToTryAgain() {
    TransactionCanceledException disputed = TransactionCanceledException
        .builder().cancellationReasons(
            CancellationReason.builder().code("TransactionConflict").build(),
            CancellationReason.builder().code("None").build(),
            CancellationReason.builder().code("None").build())
        .build();
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(disputed));

    var pending = adapter.accept(intake);
    assertThrows(TransactionCanceledException.class,
        () -> awaitResult(pending));
  }

  @Test
  void refusalOfTheReceptionItemIsNotAnsweredWithAReceipt() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceledAt(1)));

    var pending = adapter.accept(intake);
    assertThrows(TransactionCanceledException.class,
        () -> awaitResult(pending));

    verify(dynamo.client, never()).getItem(any(GetItemRequest.class));
  }

  @Test
  void replayWithAnEmptyStoredItemIsNotAnsweredWithAReceipt() {
    when(dynamo.client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceledAt(2)));
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(GetItemResponse.builder()
            .item(Map.of()).build()));

    var pending = adapter.accept(intake);
    assertThrows(TransactionCanceledException.class,
        () -> awaitResult(pending));
  }

  /**
   * WHY: fora do Quarkus o registrador não tem nível configurado, e a linha
   * de nível INFO não chega ao coletor do teste sem o nível ligado aqui.
   */
  private static List<ExtLogRecord> linesDuring(Runnable work) {
    List<ExtLogRecord> lines = new ArrayList<>();
    ExtHandler handler = new ExtHandler() {

      @Override
      protected void doPublish(ExtLogRecord line) {
        line.copyMdc();
        lines.add(line);
      }
    };
    Logger logger = Logger.getLogger(DynamoInboundAcceptances.class.getName());
    Level before = logger.getLevel();
    logger.setLevel(Level.INFO);
    logger.addHandler(handler);
    try {
      work.run();
    } finally {
      logger.removeHandler(handler);
      logger.setLevel(before);
    }
    return lines;
  }

  private static TransactionCanceledException canceledAt(int refused) {
    CancellationReason[] reasons = new CancellationReason[3];
    for (int index = 0; index < reasons.length; index++) {
      reasons[index] = CancellationReason.builder()
          .code(index == refused ? "ConditionalCheckFailed" : "None").build();
    }
    return TransactionCanceledException.builder()
        .cancellationReasons(reasons).build();
  }

  private static Map<String, AttributeValue> storedKey(String fingerprint) {
    return Map.of(
        "messageId", AttributeValue.builder().s("stored-message").build(),
        "receivedAt", AttributeValue.builder().s(
            IntegrationTable.instant(NOW)).build(),
        "fingerprint", AttributeValue.builder().s(fingerprint).build());
  }

}
