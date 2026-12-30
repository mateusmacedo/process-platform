package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.processplatform.run.core.RunError;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import java.util.concurrent.atomic.AtomicInteger;
import org.mockito.ArgumentCaptor;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionCheck;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/** WHY: só o cliente de baixo nível do DynamoDB é simulado. */
final class MockedDynamo {

  static final TableName CONFIG = new TableName("run-test");
  static final String CONDITION_FAILED = "ConditionalCheckFailed";
  static final String NONE = "None";
  static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);

  DynamoRuns runs() {
    return new DynamoRuns(client, CONFIG, records());
  }

  CommandRecords records() {
    return new CommandRecords(client, CONFIG,
        new DynamoReceipts(client, CONFIG, CLOCK), CLOCK);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  static RunError assertFails(Uni<?> pending) {
    return assertThrows(RunError.class, () -> await(pending));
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

  void readsNothing() {
    when(client.getItem(any(GetItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(GetItemResponse.builder().build()));
  }

  /**
   * Responde {@code code} na conferência da marca nas primeiras {@code times}
   * transações; transação sem a conferência é aceita.
   */
  void answersTheMarkCheck(String code, int times) {
    AtomicInteger left = new AtomicInteger(times);
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenAnswer(call -> {
          TransactWriteItemsRequest request = call.getArgument(0);
          List<TransactWriteItem> actions = request.transactItems();
          int mark = markCheckOf(actions);
          if (mark < 0 || left.getAndDecrement() <= 0) {
            return CompletableFuture.completedFuture(
                TransactWriteItemsResponse.builder().build());
          }
          String[] codes = new String[actions.size()];
          Arrays.fill(codes, NONE);
          codes[mark] = code;
          return CompletableFuture.failedFuture(canceled(codes));
        });
  }

  static int markCheckOf(List<TransactWriteItem> actions) {
    for (int index = 0; index < actions.size(); index++) {
      ConditionCheck check = actions.get(index).conditionCheck();
      if (check != null
          && "WS#w-1#CLOSED".equals(check.key().get("pk").s())) {
        return index;
      }
    }
    return -1;
  }

  void sent(int transactions) {
    verify(client, times(transactions))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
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

  /** As ações de cada transação enviada, na ordem. */
  List<List<TransactWriteItem>> transactions() {
    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client, atLeastOnce()).transactWriteItems(sent.capture());
    return sent.getAllValues().stream()
        .map(TransactWriteItemsRequest::transactItems).toList();
  }

  /** As gravações da transação enviada, na ordem. */
  List<Put> puts() {
    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client).transactWriteItems(sent.capture());
    return sent.getValue().transactItems().stream().map(TransactWriteItem::put)
        .filter(Objects::nonNull).toList();
  }
}
