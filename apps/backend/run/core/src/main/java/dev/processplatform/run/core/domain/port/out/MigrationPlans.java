package dev.processplatform.run.core.domain.port.out;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Os planos de migração do workspace. A gravação confere a revisão. */
public interface MigrationPlans {

  Uni<Optional<MigrationPlan>> find(WorkspaceId workspace, MigrationPlanId id);

  Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan);

  /** Grava e deixa o recibo do pedido na mesma transação. */
  Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan,
      NewReceipt receipt, Instant at);
}
