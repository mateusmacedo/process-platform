package dev.processplatform.run.persistence;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

/** Os planos de migração na tabela do serviço, com a revisão conferida. */
@ApplicationScoped
public class DynamoMigrationPlans implements MigrationPlans {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  @Inject
  public DynamoMigrationPlans(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Optional<MigrationPlan>> find(WorkspaceId workspace,
      MigrationPlanId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(RunTable.keyOf(MigrationItems.plans(workspace, id),
            MigrationItems.PLAN_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(MigrationItems.planOf(response.item()))
            : Optional.<MigrationPlan>empty());
  }

  @Override
  public Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan) {
    return MigrationWrites.conditional(dynamo, MigrationWrites.over(table,
        MigrationItems.planImage(workspace, plan),
        plan.revision().value())).replaceWith(plan);
  }

  @Override
  public Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan,
      NewReceipt receipt, Instant at) {
    return MigrationWrites.withReceipt(dynamo, MigrationWrites.over(table,
        MigrationItems.planImage(workspace, plan),
        plan.revision().value()), receipt, at).replaceWith(plan);
  }
}
