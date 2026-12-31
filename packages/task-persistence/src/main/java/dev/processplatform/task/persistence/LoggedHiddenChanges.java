package dev.processplatform.task.persistence;

import java.util.Map;
import java.util.Objects;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.HiddenChanges;

/** A linha e a medida das mudanças que a leitura deixou de fora. */
public final class LoggedHiddenChanges implements HiddenChanges {

  static final String METRIC = "HiddenChanges";

  private static final Logger LOG = Logger.getLogger(LoggedHiddenChanges.class);

  private final MetricLines metrics;

  public LoggedHiddenChanges(MetricLines metrics) {
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  public void hidden(WorkspaceId workspace, int count) {
    LOG.debugf("Changes hidden from the reader workspaceId=%s hidden=%d",
        workspace.value(), count);
    metrics.count(METRIC, count, Map.of());
  }
}
