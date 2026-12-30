package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.port.out.MigrationReceipts;
import dev.processplatform.run.core.domain.model.MigrationError;
import dev.processplatform.run.core.domain.model.MigrationNodeMap;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.ProcessGraphs;
import io.smallrye.mutiny.Uni;

/**
 * Cria o plano de migração entre duas versões do mesmo processo. Sem mapa, o
 * inicial liga cada nó da origem ao nó de mesmo id no destino; com mapa, cada
 * nó é conferido contra os dois grafos. A criação exige
 * {@code executions:migrate}
 * e a leitura das versões, que o {@code process} confere pela credencial de
 * quem
 * pediu.
 */
public final class CreateMigrationPlan {

  private final Grants grants;
  private final MigrationPlans plans;
  private final ProcessGraphs graphs;
  private final MigrationReceipts receipts;
  private final Clock clock;

  public CreateMigrationPlan(Grants grants, MigrationPlans plans,
      ProcessGraphs graphs, MigrationReceipts receipts, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.plans = Objects.requireNonNull(plans, "plans");
    this.graphs = Objects.requireNonNull(graphs, "graphs");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<MigrationPlan> execute(WorkspaceId workspace, MigrationPlanId id,
      ProcessRef from, ProcessRef to, Optional<Map<String, String>> nodeMap,
      MigrationKey key) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> {
          ReceiptScope scope = key.scopeOf(workspace, actor);
          return KeyedMigration.run(receipts, scope, key,
              found -> Uni.createFrom()
                  .item(found.result(MigrationPlan.class)),
              () -> planned(workspace, id, from, to, nodeMap, actor)
                  .flatMap(plan -> plans.save(workspace, plan,
                      new NewReceipt(scope, key.requestHash(), plan),
                      clock.instant())));
        });
  }

  private Uni<MigrationPlan> planned(WorkspaceId workspace, MigrationPlanId id,
      ProcessRef from, ProcessRef to, Optional<Map<String, String>> nodeMap,
      Actor actor) {
    return graphs.find(workspace, from).flatMap(
        fromGraph -> graphs.find(workspace, to).map(toGraph -> {
          if (fromGraph.isEmpty() || toGraph.isEmpty()) {
            throw MigrationError.planInvalid(
                "A versão de origem ou de destino não existe no workspace.");
          }
          return nodeMap.isPresent()
              ? new MigrationPlan(id, workspace, from, to,
                  MigrationNodeMap.checked(nodeMap.get(), fromGraph.get(),
                      toGraph.get()),
                  Revision.unsaved(), actor, clock.instant())
              : MigrationPlan.create(id, workspace, from, to, fromGraph.get(),
                  toGraph.get(), actor, clock.instant());
        }));
  }
}
