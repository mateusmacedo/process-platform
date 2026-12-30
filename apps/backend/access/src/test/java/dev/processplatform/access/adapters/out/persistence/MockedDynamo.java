package dev.processplatform.access.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.mockito.ArgumentCaptor;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;
import software.amazon.awssdk.services.dynamodb.paginators.QueryPublisher;
import software.amazon.awssdk.services.dynamodb.paginators.ScanPublisher;

/**
 * WHY: só o cliente de baixo nível é simulado. O cliente enhanced é o de
 * verdade, para o teste cobrir também o mapeamento dos itens e o controle de
 * versão que ele aplica nas gravações.
 */
final class MockedDynamo {

  static final AccessConfig CONFIG = onTable("access-test");
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);
  final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(client).build();

  MockedDynamo() {
    when(client.queryPaginator(any(QueryRequest.class)))
        .thenAnswer(call -> new QueryPublisher(client, call.getArgument(0)));
    when(client.scanPaginator(any(ScanRequest.class)))
        .thenAnswer(call -> new ScanPublisher(client, call.getArgument(0)));
  }

  /** A configuração do serviço com outra tabela, como a do Floci. */
  static AccessConfig onTable(String tableName) {
    return new Config(tableName, "platform-admins", new TokenConfig(),
        new MachineConfig(Optional.empty(), "directory.read",
            "workspaces.status"));
  }

  static <T> Map<String, AttributeValue> row(Class<T> type, T item) {
    return TableSchema.fromBean(type).itemToMap(item, true);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  static AccessError assertFails(Uni<?> pending) {
    return assertThrows(AccessError.class, () -> await(pending));
  }

  /** A transação cancelada, com o motivo de cada ação. */
  static TransactionCanceledException canceled(String... codes) {
    List<CancellationReason> reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build())
        .toList();
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(reasons).build();
  }

  @SafeVarargs
  final void reads(Map<String, AttributeValue>... rows) {
    Iterator<Map<String, AttributeValue>> next = Arrays.asList(rows)
        .iterator();
    when(client.getItem(any(GetItemRequest.class)))
        .thenAnswer(call -> CompletableFuture.completedFuture(
            GetItemResponse.builder().item(next.next()).build()));
  }

  /** A réplica atrasada: só a leitura forte vê os itens. */
  @SafeVarargs
  final void readsOnlyStrongly(Map<String, AttributeValue>... rows) {
    Iterator<Map<String, AttributeValue>> next = Arrays.asList(rows)
        .iterator();
    when(client.getItem(any(GetItemRequest.class))).thenAnswer(call -> {
      GetItemRequest request = call.getArgument(0);
      Map<String, AttributeValue> found = Boolean.TRUE
          .equals(request.consistentRead()) ? next.next() : Map.of();
      return CompletableFuture
          .completedFuture(GetItemResponse.builder().item(found).build());
    });
  }

  void queries(List<Map<String, AttributeValue>> rows) {
    when(client.query(any(QueryRequest.class))).thenReturn(CompletableFuture
        .completedFuture(QueryResponse.builder().items(rows).build()));
  }

  void queryPages(QueryResponse... pages) {
    Iterator<QueryResponse> next = Arrays.asList(pages).iterator();
    when(client.query(any(QueryRequest.class))).thenAnswer(
        call -> CompletableFuture.completedFuture(next.next()));
  }

  List<QueryRequest> queriesSent() {
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(client, atLeastOnce()).query(sent.capture());
    return sent.getAllValues();
  }

  void scans(ScanResponse... pages) {
    Iterator<ScanResponse> next = Arrays.asList(pages).iterator();
    when(client.scan(any(ScanRequest.class))).thenAnswer(
        call -> CompletableFuture.completedFuture(next.next()));
  }

  List<ScanRequest> scansSent() {
    ArgumentCaptor<ScanRequest> sent = ArgumentCaptor
        .forClass(ScanRequest.class);
    verify(client, atLeastOnce()).scan(sent.capture());
    return sent.getAllValues();
  }

  GetItemRequest itemRead() {
    ArgumentCaptor<GetItemRequest> sent = ArgumentCaptor
        .forClass(GetItemRequest.class);
    verify(client).getItem(sent.capture());
    return sent.getValue();
  }

  void acceptsWrites() {
    when(client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
    when(client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(DeleteItemResponse.builder().build()));
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));
  }

  void acceptsUpdates() {
    when(client.updateItem(any(UpdateItemRequest.class))).thenReturn(
        CompletableFuture
            .completedFuture(UpdateItemResponse.builder().build()));
  }

  UpdateItemRequest update() {
    ArgumentCaptor<UpdateItemRequest> sent = ArgumentCaptor
        .forClass(UpdateItemRequest.class);
    verify(client).updateItem(sent.capture());
    return sent.getValue();
  }

  void refusesWrites(RuntimeException failure) {
    when(client.putItem(any(PutItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
  }

  QueryRequest query() {
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(client).query(sent.capture());
    return sent.getValue();
  }

  PutItemRequest put() {
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(client).putItem(sent.capture());
    return sent.getValue();
  }

  TransactWriteItemsRequest transaction() {
    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client).transactWriteItems(sent.capture());
    return sent.getValue();
  }

  private record Config(String tableName, String platformAdminGroup,
      Token token, Machine machine) implements AccessConfig {
  }

  private record MachineConfig(Optional<List<String>> clientIds, String scope,
      String statusScope) implements AccessConfig.Machine {
  }

  private record TokenConfig() implements AccessConfig.Token {

    @Override
    public String clientClaim() {
      return "client_id";
    }

    @Override
    public String clientId() {
      return "test-client";
    }

    @Override
    public Optional<String> useClaim() {
      return java.util.Optional.empty();
    }

    @Override
    public Optional<String> use() {
      return java.util.Optional.empty();
    }
  }
}
