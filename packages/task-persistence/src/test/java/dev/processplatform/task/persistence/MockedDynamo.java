package dev.processplatform.task.persistence;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.processplatform.task.core.TaskError;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.mockito.ArgumentCaptor;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.paginators.QueryPublisher;

/** WHY: só o cliente de baixo nível do DynamoDB é simulado. */
final class MockedDynamo {

  static final TableName CONFIG = new TableName("task-test");
  static final String CONDITION_FAILED = "ConditionalCheckFailed";
  static final String NONE = "None";
  static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);

  MockedDynamo() {
    when(client.queryPaginator(any(QueryRequest.class)))
        .thenAnswer(call -> new QueryPublisher(client, call.getArgument(0)));
  }

  DynamoTasks tasks() {
    return new DynamoTasks(client, CONFIG, records());
  }

  CommandRecords records() {
    return new CommandRecords(client, CONFIG,
        new DynamoReceipts(client, CONFIG, CLOCK), CLOCK);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  static TaskError assertFails(Uni<?> pending) {
    return assertThrows(TaskError.class, () -> await(pending));
  }

  static TransactionCanceledException canceled(String... codes) {
    CancellationReason[] reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build())
        .toArray(CancellationReason[]::new);
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(reasons).build();
  }

  void reads(Map<String, AttributeValue> row) {
    when(client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(GetItemResponse.builder().item(row).build()));
  }

  /** Responde a leitura de cada item pela chave de partição dele. */
  void readsEach(List<Map<String, AttributeValue>> rows) {
    when(client.getItem(any(GetItemRequest.class))).thenAnswer(call -> {
      GetItemRequest request = call.getArgument(0);
      String partition = request.key().get("pk").s();
      GetItemResponse.Builder response = GetItemResponse.builder();
      for (Map<String, AttributeValue> row : rows) {
        if (row.get("pk").s().equals(partition)) {
          response.item(row);
        }
      }
      return CompletableFuture.completedFuture(response.build());
    });
  }

  void queryPages(QueryResponse... pages) {
    Iterator<QueryResponse> next = Arrays.asList(pages).iterator();
    when(client.query(any(QueryRequest.class))).thenAnswer(
        call -> CompletableFuture.completedFuture(next.next()));
  }

  /** Responde cada consulta pela partição que ela pede; vazia se não há. */
  void answersByPartition(Map<String, QueryResponse> pages) {
    when(client.query(any(QueryRequest.class))).thenAnswer(call -> {
      QueryRequest request = call.getArgument(0);
      String partition = request.expressionAttributeValues()
          .get(":partition").s();
      return CompletableFuture.completedFuture(pages.getOrDefault(partition,
          QueryResponse.builder().build()));
    });
  }

  List<QueryRequest> queries() {
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(client, atLeastOnce()).query(sent.capture());
    return sent.getAllValues();
  }

  void readsNothing() {
    when(client.getItem(any(GetItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(GetItemResponse.builder().build()));
  }

  void acceptsWrites() {
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));
  }

  void refusesWrites(RuntimeException failure) {
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
  }

  GetItemRequest get() {
    ArgumentCaptor<GetItemRequest> sent = ArgumentCaptor
        .forClass(GetItemRequest.class);
    verify(client).getItem(sent.capture());
    return sent.getValue();
  }

  /** As ações da transação enviada, na ordem. */
  List<TransactWriteItem> actions() {
    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client).transactWriteItems(sent.capture());
    return sent.getValue().transactItems();
  }

  /** As gravações da transação enviada, na ordem. */
  List<Put> puts() {
    return actions().stream().map(TransactWriteItem::put)
        .filter(Objects::nonNull).toList();
  }

  /** As remoções da transação enviada, na ordem. */
  List<Delete> deletes() {
    return actions().stream().map(TransactWriteItem::delete)
        .filter(Objects::nonNull).toList();
  }
}
