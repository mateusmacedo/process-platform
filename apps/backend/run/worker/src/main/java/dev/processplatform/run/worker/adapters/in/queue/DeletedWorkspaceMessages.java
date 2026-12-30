package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.domain.model.MigrationRecord;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.RunError;
import io.smallrye.mutiny.Uni;

/**
 * A mensagem recusada porque o workspace foi excluído é confirmada: a recusa não
 * muda na entrega seguinte, e não vai para a DLQ.
 */
final class DeletedWorkspaceMessages {

  private static final Logger LOG = Logger
      .getLogger(DeletedWorkspaceMessages.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();
  private static final String EFFECT = "run";

  private DeletedWorkspaceMessages() {
  }

  static Uni<String> confirmed(Uni<String> handled, InboxMessage message) {
    return handled.onFailure(DeletedWorkspaceMessages::isRefusal)
        .recoverWithItem(failure -> refused(message));
  }

  /** A migração que parou porque o workspace foi excluído. */
  static void abandoned(MigrationRecord migration, InboxMessage message) {
    if (migration.failedByWorkspaceDeletion()) {
      refused(message);
    }
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.WORKSPACE_DELETED;
  }

  private static String refused(InboxMessage message) {
    LogContext.during(message.logFields(),
        () -> LOG.infof("Effect refused: workspace deleted effect=%s"
            + " workspaceId=%s", EFFECT, message.workspaceId()));
    METRICS.count(MetricLines.DELETED_WORKSPACE_REFUSALS, 1,
        Map.of("effect", EFFECT));
    return "refused=workspace-deleted";
  }
}
