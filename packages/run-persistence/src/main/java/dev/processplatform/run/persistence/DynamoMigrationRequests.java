package dev.processplatform.run.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: as gravações de pedido de migração que levam comandos ao worker, numa
 * só transação do DynamoDB: o cabeçalho com a condição de revisão, os registros
 * dos itens e os comandos da outbox. Cabe porque o lote tem até 75 execuções e
 * a primeira leva, até 20 comandos: 1 + 75 + 20 é menos que 100 itens.
 */
@ApplicationScoped
public class DynamoMigrationRequests implements MigrationRequests {

  static final String ANALYSIS_REQUESTED = "run.analysis-requested.v1";
  static final String MIGRATE_REQUESTED = "run.migrate-requested.v1";
  private static final String CHANGED = "O pedido de migração mudou ou já"
      + " existe. Recarregue e tente de novo.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  @Inject
  public DynamoMigrationRequests(DynamoDbAsyncClient dynamo,
      TableName tableName, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.clock = clock;
  }

  record AnalysisCommand(String planId, String analysisId) {
  }

  record MigrateCommand(String planId, String runId) {
  }

  @Override
  public Uni<Void> startAnalysis(WorkspaceId workspace,
      MigrationAnalysis analysis, CommandContext context) {
    Instant now = clock.instant();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(put(MigrationWrites.over(table,
        MigrationItems.analysisImage(workspace, analysis),
        analysis.revision().value())));
    String body = JsonText.write(new AnalysisCommand(analysis.plan().value(),
        analysis.id().value()));
    actions.add(TransactionActions.putIfAbsent(table,
        OutboxItem.command(workspace, ANALYSIS_REQUESTED,
            analysis.id().value(), body, context, now,
            new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE,
                ChangeLog.Scope.NONE))));
    return submit(actions);
  }

  @Override
  public Uni<Void> startBatch(WorkspaceId workspace, MigrationBatch batch,
      List<MigrationRecord> rows, List<RunId> sending,
      CommandContext context) {
    Instant now = clock.instant();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(put(MigrationWrites.over(table,
        MigrationItems.batchImage(workspace, batch),
        batch.revision().value())));
    for (MigrationRecord row : rows) {
      actions.add(put(MigrationWrites.over(table,
          MigrationItems.recordImage(workspace, row),
          row.revision().value())));
    }
    for (RunId run : sending) {
      String body = JsonText.write(new MigrateCommand(batch.plan().value(),
          run.value()));
      actions.add(TransactionActions.putIfAbsent(table,
          OutboxItem.command(workspace, MIGRATE_REQUESTED, run.value(), body,
              context, now, new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE,
                  ChangeLog.Scope.NONE.withRun(run.value())))));
    }
    return submit(actions);
  }

  @Override
  public Uni<Void> enqueueBatchItems(WorkspaceId workspace,
      List<MigrationRecord> rows, List<RunId> sending,
      CommandContext context) {
    if (rows.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    Instant now = clock.instant();
    List<TransactWriteItem> actions = new ArrayList<>();
    for (MigrationRecord row : rows) {
      actions.add(put(MigrationWrites.over(table,
          MigrationItems.recordImage(workspace, row),
          row.revision().value())));
    }
    for (RunId run : sending) {
      String body = JsonText.write(new MigrateCommand(
          rows.get(0).plan().value(), run.value()));
      actions.add(TransactionActions.putIfAbsent(table,
          OutboxItem.command(workspace, MIGRATE_REQUESTED, run.value(), body,
              context, now, new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE,
                  ChangeLog.Scope.NONE.withRun(run.value())))));
    }
    return submit(actions);
  }

  private static TransactWriteItem put(PutItemRequest request) {
    return TransactWriteItem.builder().put(put -> fillPut(put, request))
        .build();
  }

  private static void fillPut(Put.Builder put, PutItemRequest request) {
    put.tableName(request.tableName()).item(request.item());
    if (request.conditionExpression() != null) {
      put.conditionExpression(request.conditionExpression());
    }
    if (request.hasExpressionAttributeNames()) {
      put.expressionAttributeNames(request.expressionAttributeNames());
    }
    if (request.hasExpressionAttributeValues()) {
      put.expressionAttributeValues(request.expressionAttributeValues());
    }
  }

  private Uni<Void> submit(List<TransactWriteItem> actions) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onFailure(TransactionCanceledException.class)
        .transform(failure -> RunError.conflict(CHANGED))
        .replaceWithVoid();
  }
}
