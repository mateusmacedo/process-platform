package dev.processplatform.run.worker.adapters.in.engine;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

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

/**
 * A tabela das execuções em memória, atrás do cliente do DynamoDB, com o
 * número de ações de cada transação gravada. Como o serviço, recusa a
 * transação de mais de 100 ações e a que tem uma condição que não vale.
 */
final class TransactedTable {

  static final int MAX_ACTIONS = 100;
  private static final String ABSENT = "attribute_not_exists";
  private static final String ACCEPTED = "None";
  private static final String REFUSED = "ConditionalCheckFailed";

  private final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);
  private final Map<String, Map<String, AttributeValue>> items = new HashMap<>();
  private final List<Integer> committed = new ArrayList<>();

  TransactedTable() {
    when(client.getItem(any(GetItemRequest.class)))
        .thenAnswer(call -> CompletableFuture
            .completedFuture(read(call.getArgument(0))));
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenAnswer(call -> write(call.getArgument(0)));
  }

  DynamoDbAsyncClient client() {
    return client;
  }

  /** Quantas ações teve cada transação gravada, na ordem. */
  List<Integer> committed() {
    return List.copyOf(committed);
  }

  private GetItemResponse read(GetItemRequest request) {
    Map<String, AttributeValue> found = items.get(keyOf(request.key()));
    return found == null
        ? GetItemResponse.builder().build()
        : GetItemResponse.builder().item(found).build();
  }

  private CompletableFuture<TransactWriteItemsResponse> write(
      TransactWriteItemsRequest request) {
    List<TransactWriteItem> actions = request.transactItems();
    if (actions.size() > MAX_ACTIONS) {
      return CompletableFuture.failedFuture(new IllegalArgumentException(
          "a transação tem " + actions.size() + " ações"));
    }
    List<String> codes = actions.stream()
        .map(action -> accepts(action) ? ACCEPTED : REFUSED).toList();
    if (codes.contains(REFUSED)) {
      return CompletableFuture.failedFuture(canceled(codes));
    }
    actions.forEach(this::apply);
    committed.add(actions.size());
    return CompletableFuture
        .completedFuture(TransactWriteItemsResponse.builder().build());
  }

  /** A conferência pura só pede que o item falte, como a da marca. */
  private boolean accepts(TransactWriteItem action) {
    ConditionCheck check = action.conditionCheck();
    return check == null
        ? acceptsPut(action.put())
        : !items.containsKey(keyOf(check.key()));
  }

  /** A condição de o item faltar ou a de ele estar na revisão lida. */
  private boolean acceptsPut(Put put) {
    if (put == null || put.conditionExpression() == null) {
      return true;
    }
    Map<String, AttributeValue> stored = items.get(keyOf(put.item()));
    if (put.conditionExpression().startsWith(ABSENT)) {
      return stored == null;
    }
    return stored != null && stored.get("revision")
        .equals(put.expressionAttributeValues().get(":revision"));
  }

  private void apply(TransactWriteItem action) {
    if (action.put() != null) {
      items.put(keyOf(action.put().item()), action.put().item());
    }
    if (action.delete() != null) {
      items.remove(keyOf(action.delete().key()));
    }
  }

  private static String keyOf(Map<String, AttributeValue> item) {
    return item.get("pk").s() + " " + item.get("sk").s();
  }

  private static TransactionCanceledException canceled(List<String> codes) {
    List<CancellationReason> reasons = codes.stream()
        .map(code -> CancellationReason.builder().code(code).build())
        .toList();
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(reasons).build();
  }
}
