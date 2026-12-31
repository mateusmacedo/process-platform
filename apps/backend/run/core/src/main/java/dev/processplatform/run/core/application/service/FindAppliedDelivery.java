package dev.processplatform.run.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.AppliedDeliveries;
import io.smallrye.mutiny.Uni;

/**
 * Procura no registro a entrega que a execução não tem na memória, antes de
 * aplicá-la (ADR 0029); vazio quando ela é nova.
 */
public final class FindAppliedDelivery {

  public record Query(WorkspaceId workspace, RunId run,
      AppliedDelivery.Kind kind, String id) {

    public Query {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(id, "id");
    }
  }

  private final AppliedDeliveries applied;

  public FindAppliedDelivery(AppliedDeliveries applied) {
    this.applied = Objects.requireNonNull(applied, "applied");
  }

  public Uni<Optional<AppliedDelivery>> execute(Query query) {
    Objects.requireNonNull(query, "query");
    return applied.find(query.workspace(), query.run(), query.kind(),
        query.id());
  }
}
