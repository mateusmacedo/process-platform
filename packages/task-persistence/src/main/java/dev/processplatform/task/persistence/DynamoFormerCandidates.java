package dev.processplatform.task.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.FormerCandidates;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: quem respondia até a reatribuição sai do registro dela no histórico da
 * tarefa, cuja chave começa pelo instante do fato. O registro gravado antes de
 * o fato levar {@code formerCandidates} responde ninguém.
 */
@ApplicationScoped
public class DynamoFormerCandidates implements FormerCandidates {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoFormerCandidates(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = Objects.requireNonNull(dynamo, "dynamo");
    this.table = tableName.value();
  }

  @Override
  public Uni<TaskCandidates> until(WorkspaceId workspace, TaskId task,
      Instant reassignedAt) {
    QueryRequest query = QueryRequest.builder().tableName(table)
        .keyConditionExpression(
            TaskTable.PARTITION_KEY + " = :partition AND begins_with("
                + TaskTable.SORT_KEY + ", :instant)")
        .expressionAttributeValues(Map.of(":partition",
            TaskTable.text(TaskTable.task(workspace, task)), ":instant",
            TaskTable.text(TaskTable.activity(reassignedAt, ""))))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(query))
        .map(response -> formerIn(response.items()));
  }

  private static TaskCandidates formerIn(
      List<Map<String, AttributeValue>> items) {
    Set<String> keys = new TreeSet<>();
    for (Map<String, AttributeValue> item : items) {
      if (TaskAssigned.ASSIGNED
          .equals(TaskActivityItem.toActivity(item).type())) {
        keys.addAll(EventBodies
            .formerCandidatesIn(TaskActivityItem.toActivity(item).body()));
      }
    }
    return TaskCandidates.ofKeys(List.copyOf(keys));
  }
}
