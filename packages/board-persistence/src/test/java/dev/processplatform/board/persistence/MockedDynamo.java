package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import org.mockito.ArgumentCaptor;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionCheck;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;
import software.amazon.awssdk.services.dynamodb.paginators.QueryPublisher;

/**
 * WHY: só o cliente de baixo nível é simulado. O cliente enhanced é o de
 * verdade, para o teste cobrir também o mapeamento dos itens e as expressões
 * que ele monta nas gravações.
 */
final class MockedDynamo {

  static final TableName CONFIG = new TableName("board-test");
  static final String CONDITION_FAILED = "ConditionalCheckFailed";
  static final String NONE = "None";
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  static final Actor ANA = Actor.of(new PersonId("p-ana"));
  static final CommandContext CONTEXT = new CommandContext(ANA,
      new IdempotencyKey("key-1"), "hash-1", "req-1");
  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);
  private final AtomicInteger events = new AtomicInteger();
  final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(client).build();

  MockedDynamo() {
    when(client.queryPaginator(any(QueryRequest.class)))
        .thenAnswer(call -> new QueryPublisher(client, call.getArgument(0)));
  }

  static Authorship by(WorkspaceId workspace) {
    return new Authorship(workspace, ANA, NOW);
  }

  /** NOTE: os eventos ganham ids em ordem, {@code event-1}, {@code event-2}... */
  CommandRecords records() {
    return new CommandRecords(client, CONFIG,
        new DynamoReceipts(client, CONFIG, CLOCK), CLOCK,
        () -> "event-" + events.incrementAndGet());
  }

  static <T> Map<String, AttributeValue> row(Class<T> type, T item) {
    return TableSchema.fromBean(type).itemToMap(item, true);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  static BoardError assertFails(Uni<?> pending) {
    return assertThrows(BoardError.class, () -> await(pending));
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

  void queryPages(QueryResponse... pages) {
    Iterator<QueryResponse> next = Arrays.asList(pages).iterator();
    when(client.query(any(QueryRequest.class))).thenAnswer(
        call -> CompletableFuture.completedFuture(next.next()));
  }

  void answersUpdates(List<CompletableFuture<UpdateItemResponse>> responses) {
    Iterator<CompletableFuture<UpdateItemResponse>> next = responses.iterator();
    when(client.updateItem(any(UpdateItemRequest.class)))
        .thenAnswer(call -> next.next());
  }

  UpdateItemRequest updated() {
    ArgumentCaptor<UpdateItemRequest> sent = ArgumentCaptor
        .forClass(UpdateItemRequest.class);
    verify(client).updateItem(sent.capture());
    return sent.getValue();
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

  List<QueryRequest> queries() {
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(client, atLeastOnce()).query(sent.capture());
    return sent.getAllValues();
  }

  TransactWriteItemsRequest transaction() {
    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client).transactWriteItems(sent.capture());
    return sent.getValue();
  }
}
