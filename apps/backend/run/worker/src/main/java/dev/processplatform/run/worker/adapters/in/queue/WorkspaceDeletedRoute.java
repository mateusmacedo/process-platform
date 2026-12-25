package dev.processplatform.run.worker.adapters.in.queue;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.CancelWorkspaceRuns;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A exclusão do workspace que o {@code access} publicou
 * ({@code workspace.deleted.v1}, ADR 0046): as execuções abertas dele são
 * canceladas em nome do sistema pelo {@code CancelWorkspaceRuns} do
 * {@code run-core}. Workspace sem execução aberta é sucesso sem efeito.
 */
@ApplicationScoped
public class WorkspaceDeletedRoute implements InboxRoute {

  private static final Logger LOG = Logger
      .getLogger(WorkspaceDeletedRoute.class);

  private final CancelWorkspaceRuns cancelWorkspaceRuns;

  public WorkspaceDeletedRoute(CancelWorkspaceRuns cancelWorkspaceRuns) {
    this.cancelWorkspaceRuns = cancelWorkspaceRuns;
  }

  @Override
  public String type() {
    return "workspace.deleted.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    String deleted = new MessageBody(message.body()).text("workspaceId");
    if (!deleted.equals(message.workspaceId())) {
      throw new MalformedMessage("O workspace do corpo (" + deleted
          + ") não é o do envelope (" + message.workspaceId() + ")");
    }
    return cancelWorkspaceRuns
        .execute(new CancelWorkspaceRuns.Command(
            new WorkspaceId(message.workspaceId()), message.context()))
        .invoke(requested -> LogContext.during(message.logFields(),
            () -> LOG.infof("Execuções do workspace excluído canceladas:"
                + " workspaceId=%s eventId=%s pedidos=%d",
                message.workspaceId(), message.eventId(), requested)))
        .replaceWith(OWN_LINE);
  }
}
