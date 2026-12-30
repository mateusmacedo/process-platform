package dev.processplatform.run.core.application.service;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import io.smallrye.mutiny.Uni;

public class InMemoryMigrationPlans implements MigrationPlans {

  private final InMemoryMigrationReceipts receipts;
  private final Map<MigrationPlanId, MigrationPlan> plans = new ConcurrentHashMap<>();

  public InMemoryMigrationPlans() {
    this(new InMemoryMigrationReceipts());
  }

  public InMemoryMigrationPlans(InMemoryMigrationReceipts receipts) {
    this.receipts = receipts;
  }

  public InMemoryMigrationReceipts receipts() {
    return receipts;
  }

  @Override
  public Uni<Optional<MigrationPlan>> find(WorkspaceId workspace,
      MigrationPlanId id) {
    return Uni.createFrom().item(Optional.ofNullable(plans.get(id)));
  }

  @Override
  public Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan) {
    plans.put(plan.id(), plan);
    return Uni.createFrom().item(plan);
  }

  @Override
  public Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan,
      NewReceipt receipt, Instant at) {
    return receipts.record(receipt, at)
        .flatMap(ignored -> save(workspace, plan));
  }

  public void clear() {
    plans.clear();
    receipts.clear();
  }
}
