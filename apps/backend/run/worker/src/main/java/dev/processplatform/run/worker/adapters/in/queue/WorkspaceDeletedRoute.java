package dev.processplatform.run.worker.adapters.in.queue;

import java.time.Instant;
import java.util.Objects;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.CancelWorkspaceRuns;
import dev.processplatform.run.core.application.service.RemoveStartSubscriptions.Removal;
import dev.processplatform.run.core.application.service.RemoveStartSubscriptions;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * A exclusão do workspace que o {@code access} publicou
 * ({@code workspace.deleted.v1}, ADR 0046): as execuções abertas dele são
 * canceladas em nome do sistema pelo {@code CancelWorkspaceRuns} do
 * {@code run-core}, e os Inícios que os vínculos dele inscreveram saem antes,
 * para nenhum abrir outra. Workspace sem execução nem Início é sucesso sem
 * efeito.
 */
@ApplicationScoped
public class WorkspaceDeletedRoute implements InboxRoute {

  private static final Logger LOG = Logger
      .getLogger(WorkspaceDeletedRoute.class);

  private final CancelWorkspaceRuns cancelWorkspaceRuns;
  private final RemoveStartSubscriptions removeStarts;
  private final WorkspaceClosures closures;

  @Inject
  public WorkspaceDeletedRoute(CancelWorkspaceRuns cancelWorkspaceRuns,
      RemoveStartSubscriptions removeStarts, WorkspaceClosures closures) {
    this.cancelWorkspaceRuns = cancelWorkspaceRuns;
    this.removeStarts = removeStarts;
    this.closures = Objects.requireNonNull(closures, "closures");
  }

  @Override
  public String type() {
    return "workspace.deleted.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    requireContract(message);
    String deleted = new MessageBody(message.body()).text("workspaceId");
    if (!deleted.equals(message.workspaceId())) {
      throw new MalformedMessage("O workspace do corpo (" + deleted
          + ") não é o do envelope (" + message.workspaceId() + ")");
    }
    WorkspaceId workspace = new WorkspaceId(message.workspaceId());
    return closed(message, workspace)
        .chain(() -> removeStarts.ofWorkspace(workspace))
        .flatMap(removed -> cancelWorkspaceRuns
            .execute(
                new CancelWorkspaceRuns.Command(workspace, message.context()))
            .invoke(requested -> register(message, removed, requested)))
        .replaceWith(OWN_LINE);
  }

  /** WHY: a exclusão não se desfaz; só vale a que segue o contrato. */
  private static void requireContract(InboxMessage message) {
    if (!"access".equals(message.origin()) || message.aggregateVersion() < 1) {
      throw new MalformedMessage(
          "A exclusão de workspace não vem do access ou não traz a versão");
    }
  }

  /** WHY: a marca vem antes, para nada nascer durante o cancelamento. */
  private Uni<Void> closed(InboxMessage message, WorkspaceId workspace) {
    String deletedBy = new MessageBody(message.body()).text("deletedBy");
    Instant at = message.occurredAt().orElseThrow(() -> new MalformedMessage(
        "O evento de exclusão não traz occurredAt"));
    return closures.markClosed(new WorkspaceClosure(workspace,
        new PersonId(deletedBy), message.eventId(), at));
  }

  private static void register(InboxMessage message, Removal removed,
      int requested) {
    LogContext.during(message.logFields(),
        () -> LOG.infof("Execuções do workspace excluído canceladas:"
            + " workspaceId=%s eventId=%s pedidos=%d vínculos=%d inícios=%d"
            + " agendamentosEncerrados=%d", message.workspaceId(),
            message.eventId(), requested, removed.bindings(), removed.starts(),
            removed.closedTimers()));
  }
}
