package dev.playground.run.worker.adapters.in.queue;

import dev.playground.run.core.application.service.MigrationConductor;
import dev.playground.run.core.domain.model.MigrationPlanId;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O comando interno {@code run.migrate-requested.v1}: leva o registro da
 * migração um passo adiante. O corpo traz o plano e a execução antiga, que são
 * a chave do registro.
 */
@ApplicationScoped
public class MigrateRunRoute implements InboxRoute {

  static final int MAX_STEPS_PER_DELIVERY = 16;

  private final MigrationConductor conductor;

  public MigrateRunRoute(MigrationConductor conductor) {
    this.conductor = conductor;
  }

  @Override
  public String type() {
    return "run.migrate-requested.v1";
  }

  @Override
  public Uni<Void> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    return conductor.advanceUntilWait(new MigrationConductor.Step(
        new WorkspaceId(message.workspaceId()),
        new MigrationPlanId(body.text("planId")),
        new RunId(body.text("runId")),
        message.context().correlationId()), MAX_STEPS_PER_DELIVERY)
        .replaceWithVoid();
  }
}
