package dev.processplatform.task.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Tasks;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: uma página da lista de tarefas sobre um índice: o {@code gsi2}, das
 * tarefas do quadro, quando o pedido traz o quadro, e o {@code gsi1}, das do
 * workspace, quando não traz; o estado pedido é o começo da chave de
 * ordenação. O cursor é a chave da última tarefa lida, em texto opaco, e só
 * vale para a mesma lista.
 */
record TaskListing(String index, String partition,
    Optional<String> statePrefix) {

  private static final String SEPARATOR = "\n";
  private static final int CURSOR_PARTS = 4;
  private static final String INVALID_CURSOR = "O cursor da página é"
      + " inválido.";

  static TaskListing of(WorkspaceId workspace, Tasks.Listing listing) {
    Optional<String> prefix = listing.state()
        .map(TaskState::value)
        .map(state -> state + TaskTable.SEPARATOR);
    return listing.board()
        .map(board -> new TaskListing("gsi2",
            TaskTable.tasksOfBoard(workspace, board), prefix))
        .orElseGet(() -> new TaskListing("gsi1", TaskTable.tasks(workspace),
            prefix));
  }

  QueryRequest query(String table, int limit, String cursor) {
    Map<String, AttributeValue> values = new HashMap<>();
    values.put(":partition", TaskTable.text(partition));
    String condition = partitionKey() + " = :partition";
    if (statePrefix.isPresent()) {
      values.put(":state", TaskTable.text(statePrefix.get()));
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
        lastKey.get(TaskTable.PARTITION_KEY).s(),
        lastKey.get(TaskTable.SORT_KEY).s(), lastKey.get(partitionKey()).s(),
        lastKey.get(sortKey()).s());
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * WHY: o cursor de outra lista (outro workspace, quadro ou estado) é
   * recusado aqui; o DynamoDB o recusaria só com um erro de validação.
   */
  private Map<String, AttributeValue> startOf(String cursor) {
    String[] parts;
    try {
      parts = new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8).split(SEPARATOR, -1);
    } catch (IllegalArgumentException malformed) {
      throw TaskError.invalidInput(INVALID_CURSOR);
    }
    if (parts.length != CURSOR_PARTS || !parts[2].equals(partition)
        || !parts[3].startsWith(statePrefix.orElse(""))) {
      throw TaskError.invalidInput(INVALID_CURSOR);
    }
    return Map.of(TaskTable.PARTITION_KEY, TaskTable.text(parts[0]),
        TaskTable.SORT_KEY, TaskTable.text(parts[1]), partitionKey(),
        TaskTable.text(parts[2]), sortKey(), TaskTable.text(parts[3]));
  }

  private String partitionKey() {
    return index + "pk";
  }

  private String sortKey() {
    return index + "sk";
  }
}
