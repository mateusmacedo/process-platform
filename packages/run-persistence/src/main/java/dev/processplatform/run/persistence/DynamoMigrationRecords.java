package dev.processplatform.run.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * Os registros de migração, na partição do plano. A lista de um plano lê a
 * partição; a dos abertos de todos os planos lê o índice esparso {@code gsi4}
 * na partição única {@code MIGRATIONS#OPEN}, que o reconciliador precisa para
 * listar todos os workspaces.
 */
@ApplicationScoped
public class DynamoMigrationRecords implements MigrationRecords {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  @Inject
  public DynamoMigrationRecords(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Optional<MigrationRecord>> find(WorkspaceId workspace,
      MigrationPlanId plan, RunId run) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(RunTable.keyOf(MigrationItems.plans(workspace, plan),
            MigrationItems.recordSortKey(run)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(MigrationItems.recordOf(response.item()))
            : Optional.<MigrationRecord>empty());
  }

  @Override
  public Uni<List<MigrationRecord>> listUnfinished(WorkspaceId workspace,
      MigrationPlanId plan) {
    QueryRequest.Builder query = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(
            ":pk", RunTable.text(MigrationItems.plans(workspace, plan)),
            ":prefix", RunTable.text(MigrationItems.RECORD_PREFIX)));
    return MigrationWrites.allItems(dynamo, query)
        .map(items -> items.stream()
            .map(MigrationItems::recordOf)
            .filter(migrationRecord -> !migrationRecord.stage().terminal())
            .toList());
  }

  @Override
  public Uni<List<OpenMigration>> listOpen() {
    QueryRequest.Builder query = QueryRequest.builder().tableName(table)
        .indexName(MigrationItems.OPEN_INDEX)
        .keyConditionExpression(MigrationItems.OPEN_PARTITION_KEY + " = :pk")
        .expressionAttributeValues(Map.of(":pk",
            RunTable.text(MigrationItems.OPEN_PARTITION)));
    return MigrationWrites.allItems(dynamo, query)
        .map(items -> items.stream().map(MigrationItems::openOf).toList());
  }

  @Override
  public Uni<MigrationRecord> save(WorkspaceId workspace,
      MigrationRecord migrationRecord) {
    Map<String, AttributeValue> image = MigrationItems.recordImage(workspace,
        migrationRecord);
    return MigrationWrites.conditional(dynamo,
        MigrationWrites.over(table, image, migrationRecord.revision().value()))
        .replaceWith(migrationRecord);
  }
}
