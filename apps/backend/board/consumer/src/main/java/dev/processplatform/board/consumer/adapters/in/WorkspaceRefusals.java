package dev.processplatform.board.consumer.adapters.in;

import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.board.core.application.service.WorkspaceStatusUnanswered;
import dev.processplatform.outbox.MetricLines;

/** A linha e a medida do efeito recusado porque o workspace foi excluído. */
public final class WorkspaceRefusals {

  public static final String SCHEDULE = "schedule";
  public static final String CARD = "card";
  public static final String AUTOMATION = "automation";
  public static final String CAPACITY = "capacity";

  private static final Logger LOG = Logger.getLogger(WorkspaceRefusals.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  private WorkspaceRefusals() {
  }

  /** A consulta ao {@code access} ficou sem resposta para o efeito. */
  public static void unanswered(String effect,
      WorkspaceStatusUnanswered failure) {
    LOG.warnf(failure.getCause(),
        "Workspace status unavailable effect=%s workspaceId=%s", effect,
        failure.workspaceId());
    METRICS.count(MetricLines.WORKSPACE_STATUS_UNAVAILABLE, 1,
        Map.of("effect", effect));
  }

  public static void refused(String effect, String workspaceId) {
    LOG.infof("Effect refused: workspace deleted effect=%s workspaceId=%s",
        effect, workspaceId);
    METRICS.count(MetricLines.DELETED_WORKSPACE_REFUSALS, 1,
        Map.of("effect", effect));
  }
}
