package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.MigrationConductor;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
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
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    Uni<String> advanced = advanced(conductor, new MigrationConductor.Step(
        new WorkspaceId(message.workspaceId()),
        new MigrationPlanId(body.text("planId")),
        new RunId(body.text("runId")),
        message.context().correlationId()), message);
    return DeletedWorkspaceMessages.confirmed(advanced, message);
  }

  /** Avança a migração e conta a recusa só na entrega que a encerrou. */
  static Uni<String> advanced(MigrationConductor conductor,
      MigrationConductor.Step step, InboxMessage message) {
    return conductor.abandonedByDeletion(step)
        .flatMap(before -> conductor
            .advanceUntilWait(step, MAX_STEPS_PER_DELIVERY)
            .invoke(migration -> {
              if (!before.booleanValue()) {
                DeletedWorkspaceMessages.abandoned(migration, message);
              }
            }))
        .map(HandledMessage::ofMigration);
  }
}
