package dev.processplatform.integration.persistence;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.mockito.ArgumentCaptor;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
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

/**
 * O cliente do DynamoDB com as respostas dadas pelo teste. O comportamento real
 * (as condições) é do Floci, no teste marcado; aqui, cada resposta e cada
 * recusa da transação é dada à mão, para ver a tradução de cada uma.
 */
final class MockedDynamo {

  static final String CONDITION_FAILED = "ConditionalCheckFailed";

  private static final Duration PATIENCE = Duration.ofSeconds(5);

  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  void item(Map<String, AttributeValue> item) {
    when(client.getItem(any(GetItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(GetItemResponse.builder()
            .item(item).build()));
  }

  void noItem() {
    when(client.getItem(any(GetItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(GetItemResponse.builder().build()));
  }

  void query(List<Map<String, AttributeValue>> items,
      Map<String, AttributeValue> lastKey) {
    QueryResponse.Builder response = QueryResponse.builder().items(items);
    if (lastKey != null) {
      response.lastEvaluatedKey(lastKey);
    }
    when(client.query(any(QueryRequest.class))).thenReturn(
        CompletableFuture.completedFuture(response.build()));
  }

  void transactionCommitted() {
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));
  }

  void transactionCanceled(String... codes) {
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceled(codes)));
  }

  void updateCommitted() {
    when(client.updateItem(any(UpdateItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(UpdateItemResponse.builder()
            .build()));
  }

  List<TransactWriteItem> transacted() {
    ArgumentCaptor<TransactWriteItemsRequest> request = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client).transactWriteItems(request.capture());
    return request.getValue().transactItems();
  }

  UpdateItemRequest updated() {
    ArgumentCaptor<UpdateItemRequest> request = ArgumentCaptor
        .forClass(UpdateItemRequest.class);
    verify(client).updateItem(request.capture());
    return request.getValue();
  }

  void updateConditionFailed() {
    when(client.updateItem(any(UpdateItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(ConditionalCheckFailedException
            .builder().message("condição").build()));
  }

  static TransactionCanceledException canceled(String... codes) {
    List<CancellationReason> reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build()).toList();
    return TransactionCanceledException.builder().message("cancelada")
        .cancellationReasons(reasons).build();
  }
}
