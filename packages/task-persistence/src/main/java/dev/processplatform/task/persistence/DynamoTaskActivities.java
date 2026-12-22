package dev.processplatform.task.persistence;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.TaskActivities;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: o histórico da tarefa, lido da partição dela com leitura forte, de
 * trás para frente: a chave começa pelo instante e termina no
 * {@code eventId}, então a ordem inversa da chave é a do mais recente ao mais
 * antigo. O cursor é a chave de ordenação do último registro lido, em texto
 * opaco, e só vale para a mesma tarefa: o que não for um registro do
 * histórico é recusado.
 */
@ApplicationScoped
public class DynamoTaskActivities implements TaskActivities {

  private static final String INVALID_CURSOR = "Cursor do histórico da"
      + " tarefa inválido";

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoTaskActivities(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    String partition = TaskTable.task(workspace, listing.task());
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .keyConditionExpression(
            TaskTable.PARTITION_KEY + " = :partition AND begins_with("
                + TaskTable.SORT_KEY + ", :prefix)")
        .expressionAttributeValues(Map.of(":partition",
            TaskTable.text(partition), ":prefix",
            TaskTable.text(TaskTable.ACTIVITY_PREFIX)))
        .scanIndexForward(false).consistentRead(true)
        .limit(listing.limit());
    if (listing.cursor() != null) {
      request.exclusiveStartKey(TaskTable.keyOf(partition,
          sortKeyOf(listing.cursor())));
    }
    QueryRequest query = request.build();
    return Uni.createFrom().completionStage(() -> dynamo.query(query))
        .map(response -> {
          List<TaskActivity> entries = new ArrayList<>();
          for (Map<String, AttributeValue> item : response.items()) {
            entries.add(TaskActivityItem.toActivity(item));
          }
          return new Results(entries,
              cursorAfter(response.lastEvaluatedKey()));
        });
  }

  private static String cursorAfter(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(lastKey
        .get(TaskTable.SORT_KEY).s().getBytes(StandardCharsets.UTF_8));
  }

  private static String sortKeyOf(String cursor) {
    String sort;
    try {
      sort = new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException malformed) {
      throw TaskError.invalidInput(INVALID_CURSOR);
    }
    if (!sort.startsWith(TaskTable.ACTIVITY_PREFIX)
        || sort.length() == TaskTable.ACTIVITY_PREFIX.length()) {
      throw TaskError.invalidInput(INVALID_CURSOR);
    }
    return sort;
  }
}
