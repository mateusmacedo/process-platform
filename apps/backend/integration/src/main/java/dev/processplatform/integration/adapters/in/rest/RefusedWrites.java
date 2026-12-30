package dev.processplatform.integration.adapters.in.rest;

import java.util.Map;

import org.jboss.logging.Logger;

import io.smallrye.mutiny.Uni;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.outbox.MetricLines;

/**
 * Registra a gravação recusada porque o workspace foi excluído: a resposta é a
 * da falta de permissão, e só a linha e a medida dizem o motivo.
 */
final class RefusedWrites {

  private static final Logger LOG = Logger.getLogger(RefusedWrites.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  private RefusedWrites() {
  }

  static <T> Uni<T> observed(Uni<T> write, String effect, String workspaceId) {
    return write.onFailure(RefusedWrites::deletedWorkspace)
        .invoke(() -> refused(effect, workspaceId));
  }

  private static boolean deletedWorkspace(Throwable failure) {
    return failure instanceof IntegrationError refusal
        && refusal.code() == IntegrationError.Code.WORKSPACE_DELETED;
  }

  private static void refused(String effect, String workspaceId) {
    LOG.infof("Write refused: workspace deleted effect=%s workspaceId=%s",
        effect, workspaceId);
    METRICS.count(MetricLines.DELETED_WORKSPACE_REFUSALS, 1,
        Map.of("effect", effect));
  }
}
