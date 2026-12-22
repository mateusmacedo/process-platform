package dev.processplatform.run.core.application.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import io.smallrye.mutiny.Uni;

public class InMemoryMigrationPlans implements MigrationPlans {

  private final Map<MigrationPlanId, MigrationPlan> plans = new ConcurrentHashMap<>();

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

  public void clear() {
    plans.clear();
  }
}
