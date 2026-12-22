package dev.processplatform.run.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: uma página da lista de execuções sobre um índice: o {@code gsi2}, das
 * execuções do cartão, quando o pedido traz o cartão, e o {@code gsi1}, das do
 * workspace, quando não traz; o ciclo de vida pedido é o começo da chave de
 * ordenação do {@code gsi1}. O cursor é a chave da última execução lida, em
 * texto opaco, e só vale para a mesma lista.
 */
record RunListing(String index, String partition,
    Optional<String> statePrefix) {

  private static final String SEPARATOR = "\n";
  private static final int CURSOR_PARTS = 4;
  private static final String INVALID_CURSOR = "O cursor da página é"
      + " inválido.";

  static RunListing of(WorkspaceId workspace, Runs.Listing listing) {
    Optional<String> prefix = listing.state()
        .map(Lifecycle::value)
        .map(state -> state + RunTable.SEPARATOR);
    return listing.card()
        .map(card -> new RunListing("gsi2",
            RunTable.runsOfCard(workspace, card), Optional.<String>empty()))
        .orElseGet(() -> new RunListing("gsi1", RunTable.runs(workspace),
            prefix));
  }

  QueryRequest query(String table, int limit, String cursor) {
    Map<String, AttributeValue> values = new HashMap<>();
    values.put(":partition", RunTable.text(partition));
    String condition = partitionKey() + " = :partition";
    if (statePrefix.isPresent()) {
      values.put(":state", RunTable.text(statePrefix.get()));
      condition += " AND begins_with(" + sortKey() + ", :state)";
    }
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .indexName(index).keyConditionExpression(condition)
        .expressionAttributeValues(values).limit(limit);
    if (cursor != null) {
      request.exclusiveStartKey(startOf(cursor));
    }
    return request.build();
  }

  /** O cursor da página seguinte; {@code null} quando a leitura acabou. */
  String cursorAfter(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    String text = String.join(SEPARATOR,
        lastKey.get(RunTable.PARTITION_KEY).s(),
        lastKey.get(RunTable.SORT_KEY).s(), lastKey.get(partitionKey()).s(),
        lastKey.get(sortKey()).s());
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * WHY: o cursor de outra lista (outro workspace, cartão ou ciclo de vida) é
   * recusado aqui; o DynamoDB o recusaria só com um erro de validação.
   */
  private Map<String, AttributeValue> startOf(String cursor) {
    String[] parts;
    try {
      parts = new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8).split(SEPARATOR, -1);
    } catch (IllegalArgumentException malformed) {
      throw RunError.invalidInput(INVALID_CURSOR);
    }
    if (parts.length != CURSOR_PARTS || !parts[2].equals(partition)
        || !parts[3].startsWith(statePrefix.orElse(""))) {
      throw RunError.invalidInput(INVALID_CURSOR);
    }
    return Map.of(RunTable.PARTITION_KEY, RunTable.text(parts[0]),
        RunTable.SORT_KEY, RunTable.text(parts[1]), partitionKey(),
        RunTable.text(parts[2]), sortKey(), RunTable.text(parts[3]));
  }

  private String partitionKey() {
    return index + "pk";
  }

  private String sortKey() {
    return index + "sk";
  }
}
