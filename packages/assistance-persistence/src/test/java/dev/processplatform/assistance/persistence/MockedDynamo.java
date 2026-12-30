package dev.processplatform.assistance.persistence;

import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.Objects;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.OngoingStubbing;

import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

/**
 * O cliente do DynamoDB com as respostas dadas pelo teste. As condições de
 * verdade são do Floci, no teste marcado; aqui, cada recusa é dada à mão, para
 * ver a tradução dela.
 */
final class MockedDynamo {

  static final String NONE = "None";
  static final String CONDITION_FAILED = "ConditionalCheckFailed";
  static final String CONFLICT = "TransactionConflict";

  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);

  void item(Map<String, AttributeValue> item) {
    when(client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(GetItemResponse.builder().item(item).build()));
  }

  void noItem() {
    when(client.getItem(any(GetItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(GetItemResponse.builder().build()));
  }

  void refusesReads() {
    when(client.getItem(any(GetItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("sem rede")));
  }

  void writes() {
    when(client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
    when(client.updateItem(any(UpdateItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(UpdateItemResponse.builder().build()));
    transactionsCanceled();
  }

  void deletes() {
    when(client.deleteItem(any(DeleteItemRequest.class))).thenReturn(
        CompletableFuture
            .completedFuture(DeleteItemResponse.builder().build()));
  }

  void refusesDeletes() {
    when(client.deleteItem(any(DeleteItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("sem rede")));
  }

  List<DeleteItemRequest> deleted() {
    ArgumentCaptor<DeleteItemRequest> request = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(client, atLeastOnce()).deleteItem(request.capture());
    return request.getAllValues();
  }

  void refusesTheCondition() {
    ConditionalCheckFailedException refusal = ConditionalCheckFailedException
        .builder().message("condição").build();
    when(client.putItem(any(PutItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(refusal));
    when(client.updateItem(any(UpdateItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(refusal));
    refusesInTransaction(write -> write.put() != null);
  }

  /** Cancela a transação pela condição de cada escrita que o teste escolher. */
  void refusesInTransaction(Predicate<TransactWriteItem> refused) {
    doAnswer(call -> {
      TransactWriteItemsRequest request = call.getArgument(0);
      if (request == null) {
        return null;
      }
      return CompletableFuture.failedFuture(canceled(request.transactItems()
          .stream().map(write -> refused.test(write) ? CONDITION_FAILED : NONE)
          .toArray(String[]::new)));
    }).when(client).transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  /**
   * O primeiro item gravado: numa gravação com recibo, o item vem antes dele.
   */
  Written writtenFirst() {
    return mockingDetails(client).getInvocations().stream()
        .map(invocation -> (Object) invocation.getArgument(0))
        .<Written>mapMulti(MockedDynamo::writtenBy).findFirst().orElseThrow();
  }

  /**
   * O item gravado, sozinho ou dentro de uma transação, com a condição dele.
   */
  Written written() {
    return mockingDetails(client).getInvocations().stream()
        .map(invocation -> (Object) invocation.getArgument(0))
        .<Written>mapMulti(MockedDynamo::writtenBy)
        .reduce((first, last) -> last).orElseThrow();
  }

  record Written(Map<String, AttributeValue> item, String condition,
      Map<String, String> names, Map<String, AttributeValue> values) {
  }

  private static void writtenBy(Object request, Consumer<Written> found) {
    if (request instanceof PutItemRequest put) {
      found.accept(new Written(put.item(), put.conditionExpression(),
          put.expressionAttributeNames(), put.expressionAttributeValues()));
    }
    if (request instanceof TransactWriteItemsRequest transaction) {
      transaction.transactItems().stream().map(TransactWriteItem::put)
          .filter(Objects::nonNull)
          .forEach(put -> found.accept(new Written(put.item(),
              put.conditionExpression(), put.expressionAttributeNames(),
              put.expressionAttributeValues())));
    }
  }

  /** As transações se cancelam na ordem dada, e a seguinte passa. */
  void transactionsCanceled(TransactionCanceledException... canceled) {
    OngoingStubbing<CompletableFuture<TransactWriteItemsResponse>> next = when(
        client.transactWriteItems(any(TransactWriteItemsRequest.class)));
    for (TransactionCanceledException failure : canceled) {
      next = next.thenReturn(CompletableFuture.failedFuture(failure));
    }
    next.thenReturn(CompletableFuture
        .completedFuture(TransactWriteItemsResponse.builder().build()));
  }

  static TransactionCanceledException canceled(String... codes) {
    List<CancellationReason> reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build()).toList();
    return TransactionCanceledException.builder().message("cancelada")
        .cancellationReasons(reasons).build();
  }

  GetItemRequest read() {
    ArgumentCaptor<GetItemRequest> request = ArgumentCaptor
        .forClass(GetItemRequest.class);
    verify(client, atLeastOnce()).getItem(request.capture());
    return request.getValue();
  }

  PutItemRequest put() {
    ArgumentCaptor<PutItemRequest> request = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(client, atLeastOnce()).putItem(request.capture());
    return request.getValue();
  }

  UpdateItemRequest update() {
    ArgumentCaptor<UpdateItemRequest> request = ArgumentCaptor
        .forClass(UpdateItemRequest.class);
    verify(client, atLeastOnce()).updateItem(request.capture());
    return request.getValue();
  }

  TransactWriteItemsRequest transaction() {
    ArgumentCaptor<TransactWriteItemsRequest> request = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client, atLeastOnce()).transactWriteItems(request.capture());
    return request.getValue();
  }

  void pages(QueryResponse... pages) {
    OngoingStubbing<CompletableFuture<QueryResponse>> next = when(
        client.query(any(QueryRequest.class)));
    for (QueryResponse page : pages) {
      next = next.thenReturn(CompletableFuture.completedFuture(page));
    }
  }

  List<QueryRequest> queries() {
    ArgumentCaptor<QueryRequest> request = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(client, atLeastOnce()).query(request.capture());
    return request.getAllValues();
  }
}
