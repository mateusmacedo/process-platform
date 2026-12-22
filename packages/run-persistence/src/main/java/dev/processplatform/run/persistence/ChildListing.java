package dev.processplatform.run.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import dev.processplatform.run.core.RunError;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: uma página das filhas de uma execução, pelos itens delas na partição
 * da mãe ({@link ChildItems}), com leitura forte. O cursor é a chave do
 * último item lido, em texto opaco, e só vale para a mesma mãe.
 */
record ChildListing(String partition) {

  private static final String SEPARATOR = "\n";
  private static final int CURSOR_PARTS = 2;
  private static final String INVALID_CURSOR = "O cursor da página é"
      + " inválido.";

  QueryRequest query(String table, int limit, String cursor) {
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .keyConditionExpression(RunTable.PARTITION_KEY
            + " = :partition AND begins_with(" + RunTable.SORT_KEY
            + ", :prefix)")
        .expressionAttributeValues(Map.of(":partition",
            RunTable.text(partition), ":prefix",
            RunTable.text(ChildItems.PREFIX)))
        .consistentRead(true).limit(limit);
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
    String text = lastKey.get(RunTable.PARTITION_KEY).s() + SEPARATOR
        + lastKey.get(RunTable.SORT_KEY).s();
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * WHY: o cursor de outra mãe, ou que não aponta uma filha, é recusado aqui;
   * o DynamoDB o recusaria só com um erro de validação.
   */
  private Map<String, AttributeValue> startOf(String cursor) {
    String[] parts;
    try {
      parts = new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8).split(SEPARATOR, -1);
    } catch (IllegalArgumentException malformed) {
      throw RunError.invalidInput(INVALID_CURSOR);
    }
    if (parts.length != CURSOR_PARTS || !parts[0].equals(partition)
        || !parts[1].startsWith(ChildItems.PREFIX)) {
      throw RunError.invalidInput(INVALID_CURSOR);
    }
    return RunTable.keyOf(parts[0], parts[1]);
  }
}
