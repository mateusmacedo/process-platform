package dev.playground.board.persistence;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.AutomationExecution;
import dev.playground.board.core.domain.model.AutomationId;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.AutomationExecutions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * O histórico das execuções das automações na partição do quadro. A gravação
 * de um registro leva o recibo da chave {@code automationId:eventId} na mesma
 * transação, e o TTL é o do recibo: enquanto o recibo vale, a entrega repetida
 * do evento acha o registro e não roda a automação de novo.
 *
 * <p>
 * NOTE: a página segue a ordem da chave, que é o {@code eventId} dentro da
 * automação, e não a cronológica. Ordenar pelo instante pede outra chave e um
 * índice, e fica como decisão em aberto.
 */
@ApplicationScoped
public class DynamoAutomationExecutions implements AutomationExecutions {

  static final java.time.Duration LIFETIME = CommandRecords.RECEIPT_LIFETIME;
  static final TableSchema<AutomationRunItem> RUN_SCHEMA = TableSchema
      .fromBean(AutomationRunItem.class);
  private static final String PARTITION = "pk";
  private static final String SORT = "sk";

  private final String table;
  private final DynamoDbAsyncClient dynamo;
  private final CommandRecords records;
  private final Clock clock;

  public DynamoAutomationExecutions(DynamoDbAsyncClient dynamo,
      TableName tableName, CommandRecords records, Clock clock) {
    this.table = tableName.value();
    this.dynamo = Objects.requireNonNull(dynamo, "dynamo");
    this.records = Objects.requireNonNull(records, "records");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Uni<AutomationExecution> find(WorkspaceId workspace, BoardId board,
      AutomationId automation, String eventId) {
    Map<String, AttributeValue> key = BoardTable.keyOf(
        BoardTable.board(workspace, board),
        BoardTable.execution(automation, eventId));
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("#pk = :pk AND #sk = :sk")
        .expressionAttributeNames(Map.of("#pk", PARTITION, "#sk", SORT))
        .expressionAttributeValues(Map.of(":pk", key.get(PARTITION),
            ":sk", key.get(SORT)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .map(response -> response.items().stream().findFirst()
            .map(item -> RUN_SCHEMA.mapToItem(item).toExecution())
            .orElse(null));
  }

  @Override
  public Uni<AutomationExecution> recordExecution(WorkspaceId workspace,
      BoardId board,
      AutomationExecution execution, CommandContext context) {
    Instant expiresAt = clock.instant().plus(LIFETIME);
    Map<String, AttributeValue> image = RUN_SCHEMA.itemToMap(
        AutomationRunItem.of(workspace, board, execution, expiresAt), true);
    TransactWriteItem put = BoardTable.put(table, image, null);
    return records.commit(List.of(put),
        new CommandRecords.Written(workspace, context, List.of(),
            Revision.unsaved(), Outcome.EXECUTED, image).on(board),
        (TransactionCanceledException canceled) -> canceled)
        .replaceWith(execution);
  }

  @Override
  public Uni<Page> of(WorkspaceId workspace, BoardId board,
      AutomationId automation, String cursor, int limit) {
    String partition = BoardTable.board(workspace, board);
    String prefix = BoardTable.executionsOf(automation);
    Map<String, AttributeValue> start = startKey(partition, prefix, cursor);
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("#pk = :pk AND begins_with(#sk, :prefix)")
        .expressionAttributeNames(Map.of("#pk", PARTITION, "#sk", SORT))
        .expressionAttributeValues(Map.of(":pk",
            AttributeValue.builder().s(partition).build(), ":prefix",
            AttributeValue.builder().s(prefix).build()))
        .limit(limit).consistentRead(true);
    if (!start.isEmpty()) {
      request.exclusiveStartKey(start);
    }
    return Uni.createFrom()
        .completionStage(() -> dynamo.query(request.build()))
        .map(response -> page(response));
  }

  private static Page page(QueryResponse response) {
    List<AutomationExecution> executions = new ArrayList<>();
    for (Map<String, AttributeValue> item : response.items()) {
      executions.add(RUN_SCHEMA.mapToItem(item).toExecution());
    }
    String next = null;
    if (response.hasLastEvaluatedKey()
        && !response.lastEvaluatedKey().isEmpty()) {
      next = encode(response.lastEvaluatedKey().get(SORT).s());
    }
    return new Page(executions, next);
  }

  /** A chave de início da página, do cursor que a página anterior deu. */
  private static Map<String, AttributeValue> startKey(String partition,
      String prefix, String cursor) {
    if (cursor == null) {
      return Map.of();
    }
    String sort = decode(cursor);
    if (!sort.startsWith(prefix)) {
      throw BoardError.invalidInput("O cursor não é deste histórico.");
    }
    return Map.of(PARTITION, AttributeValue.builder().s(partition).build(),
        SORT, AttributeValue.builder().s(sort).build());
  }

  private static String encode(String sort) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(sort.getBytes(StandardCharsets.UTF_8));
  }

  private static String decode(String cursor) {
    try {
      return new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException malformed) {
      throw BoardError.invalidInput("O cursor não é válido.");
    }
  }
}
