package dev.processplatform.task.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.WriteDisputeLines;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.TaskFiles;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * Os registros dos arquivos na partição da tarefa, com a TTL da tabela. Um
 * contador na mesma partição, escrito na transação do registro, limita os
 * envios da tarefa sem corrida.
 */
@ApplicationScoped
public class DynamoTaskFiles implements TaskFiles {

  static final String FILE_PREFIX = "FILE#";
  static final String COUNTER_SORT_KEY = "FILES";

  private static final String EXPIRES_AT = "expiresAt";
  private static final String FIELD_ID = "fieldId";
  private static final String NAME = "name";
  private static final String MEDIA_TYPE = "mediaType";
  private static final String SIZE = "size";
  private static final String AUTHOR = "author";
  private static final String REQUEST_HASH = "requestHash";
  private static final String CONDITION_FAILED = "ConditionalCheckFailed";
  private static final String CONCURRENT = "TransactionConflict";
  private static final int RETRIES = 2;

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final WriteDisputeLines disputes;

  @Inject
  public DynamoTaskFiles(DynamoDbAsyncClient dynamo, TableName tableName) {
    this(dynamo, tableName, WriteDisputeLines.ofThisApplication());
  }

  DynamoTaskFiles(DynamoDbAsyncClient dynamo, TableName tableName,
      WriteDisputeLines disputes) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.disputes = disputes;
  }

  @Override
  public Uni<List<TaskFile>> of(WorkspaceId workspace, TaskId task) {
    QueryRequest query = QueryRequest.builder().tableName(table)
        .keyConditionExpression(
            TaskTable.PARTITION_KEY + " = :partition AND begins_with("
                + TaskTable.SORT_KEY + ", :prefix)")
        .expressionAttributeValues(Map.of(":partition",
            TaskTable.text(TaskTable.task(workspace, task)), ":prefix",
            TaskTable.text(FILE_PREFIX)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(query))
        .map(response -> response.items().stream()
            .map(item -> toFile(workspace, task, item)).toList());
  }

  @Override
  public Uni<Boolean> add(TaskFile file) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(insert(file), count(file)).build();
    AtomicInteger attempts = new AtomicInteger();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onSubscription().invoke(attempts::incrementAndGet)
        .replaceWith(true).onFailure(DynamoTaskFiles::isConcurrent).retry()
        .atMost(RETRIES).onItemOrFailure()
        .invoke((added, failure) -> disputes.ended(idsOf(file.location()),
            attempts.get(), isConcurrent(failure)))
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(DynamoTaskFiles::refused);
  }

  private static Map<String, String> idsOf(FileLocation location) {
    return Map.of(LogContext.WORKSPACE_ID, location.workspace().value(),
        "taskId", location.task().value(), "fileId", location.fileId());
  }

  private static Uni<Boolean> refused(TransactionCanceledException canceled) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    if (CONDITION_FAILED.equals(reasons.get(0).code())) {
      return Uni.createFrom().item(false);
    }
    if (CONDITION_FAILED.equals(reasons.get(1).code())) {
      return Uni.createFrom().failure(TaskError.tooManyFiles(
          "Esta tarefa já recebeu o máximo de " + MAX_PER_TASK
              + " arquivos."));
    }
    return Uni.createFrom().failure(TaskError
        .conflict("Outro envio mudava a tarefa ao mesmo tempo."));
  }

  private static boolean isConcurrent(Throwable failure) {
    return failure instanceof TransactionCanceledException canceled
        && canceled.cancellationReasons().stream()
            .anyMatch(reason -> CONCURRENT.equals(reason.code()));
  }

  private TransactWriteItem insert(TaskFile file) {
    FileLocation location = file.location();
    Map<String, AttributeValue> item = Map.of(TaskTable.PARTITION_KEY,
        TaskTable.text(
            TaskTable.task(location.workspace(), location.task())),
        TaskTable.SORT_KEY, TaskTable.text(FILE_PREFIX + file.id()),
        FIELD_ID, TaskTable.text(file.fieldId()), NAME,
        TaskTable.text(file.name()), MEDIA_TYPE,
        TaskTable.text(file.mediaType()), SIZE,
        TaskTable.number(file.size()), AUTHOR,
        TaskTable.text(file.author().value()), REQUEST_HASH,
        TaskTable.text(file.requestHash()), EXPIRES_AT,
        TaskTable.number(file.expiresAt().getEpochSecond()));
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item).conditionExpression(
            "attribute_not_exists(" + TaskTable.PARTITION_KEY + ")"))
        .build();
  }

  private TransactWriteItem count(TaskFile file) {
    FileLocation location = file.location();
    return TransactWriteItem.builder().update(update -> update
        .tableName(table)
        .key(TaskTable.keyOf(
            TaskTable.task(location.workspace(), location.task()),
            COUNTER_SORT_KEY))
        .updateExpression("SET #expiresAt = :expiresAt ADD #count :one")
        .conditionExpression(
            "attribute_not_exists(#count) OR #count < :max")
        .expressionAttributeNames(
            Map.of("#expiresAt", EXPIRES_AT, "#count", "count"))
        .expressionAttributeValues(Map.of(":expiresAt",
            TaskTable.number(file.expiresAt().getEpochSecond()), ":one",
            TaskTable.number(1), ":max", TaskTable.number(MAX_PER_TASK))))
        .build();
  }

  private static TaskFile toFile(WorkspaceId workspace, TaskId task,
      Map<String, AttributeValue> item) {
    String id = item.get(TaskTable.SORT_KEY).s()
        .substring(FILE_PREFIX.length());
    return new TaskFile(new FileLocation(workspace, task, id),
        item.get(FIELD_ID).s(), item.get(NAME).s(), item.get(MEDIA_TYPE).s(),
        Integer.parseInt(item.get(SIZE).n()),
        new PersonId(item.get(AUTHOR).s()), item.get(REQUEST_HASH).s(),
        Instant.ofEpochSecond(Long.parseLong(item.get(EXPIRES_AT).n())));
  }
}
