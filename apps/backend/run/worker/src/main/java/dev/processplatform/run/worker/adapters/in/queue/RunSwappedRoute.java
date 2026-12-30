package dev.processplatform.run.worker.adapters.in.queue;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.MigrationConductor;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A resposta do {@code board} ao pedido de troca de reserva
 * ({@code card.run-swapped.v1}): a troca leva o registro ao ponto sem volta, e
 * a recusa desfaz a migração antes dele. WHY: depois do ponto sem volta o resto
 * (fechar a antiga, terminar o workflow, iniciar a nova) não espera ninguém,
 * então a mesma entrega o encadeia, em vez de esperar o período de sossego do
 * reconciliador a cada passo; se o encadeamento falha, a resposta já está
 * gravada e o reconciliador conclui para a frente.
 */
@ApplicationScoped
public class RunSwappedRoute implements InboxRoute {

  private static final Logger LOG = Logger.getLogger(RunSwappedRoute.class);

  private static final String SWAPPED = "swapped";

  private final MigrationConductor conductor;

  public RunSwappedRoute(MigrationConductor conductor) {
    this.conductor = conductor;
  }

  @Override
  public String type() {
    return "card.run-swapped.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    WorkspaceId workspace = new WorkspaceId(message.workspaceId());
    MigrationPlanId plan = new MigrationPlanId(body.text("migrationId"));
    RunId run = new RunId(body.text("fromRunId"));
    String correlation = message.context().correlationId();
    return conductor.answerSwap(new MigrationConductor.SwapAnswer(workspace,
        plan, run, SWAPPED.equals(body.text("result")),
        body.optionalText("reason"), correlation))
        .flatMap(answered -> DeletedWorkspaceMessages.confirmed(
            conductor.advanceUntilWait(new MigrationConductor.Step(workspace,
                plan, run, correlation),
                MigrateRunRoute.MAX_STEPS_PER_DELIVERY)
                .invoke(migration -> DeletedWorkspaceMessages
                    .abandoned(migration, message))
                .map(HandledMessage::ofMigration),
            message)
            .onFailure()
            .invoke(failure -> LogContext.during(message.logFields(),
                () -> LOG.warnf(failure,
                    "Migração segue pelo reconciliador plan=%s run=%s",
                    plan.value(), run.value())))
            .onFailure().recoverWithItem(OWN_LINE));
  }
}
