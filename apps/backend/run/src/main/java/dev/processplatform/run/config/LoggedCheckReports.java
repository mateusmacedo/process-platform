package dev.processplatform.run.config;

import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.CheckReports;

/**
 * O campo barrado e a exceção em log e medida. A medida da recusa é a
 * {@code RequestRefusals} de todo erro da API, com o código dela.
 */
final class LoggedCheckReports implements CheckReports {

  private static final Logger LOG = Logger.getLogger(LoggedCheckReports.class);

  private final MetricLines metrics;

  LoggedCheckReports(MetricLines metrics) {
    this.metrics = metrics;
  }

  @Override
  public void refused(WorkspaceId workspace, RunId run, IncidentId incident,
      int fields) {
    LOG.warnf("Field check refused workspaceId=%s runId=%s incidentId=%s"
        + " fields=%d", workspace.value(), run.value(), incident.value(),
        fields);
  }

  @Override
  public void overridden(WorkspaceId workspace, RunId run,
      IncidentId incident, int fields) {
    LOG.warnf("Field check overridden workspaceId=%s runId=%s incidentId=%s"
        + " fields=%d", workspace.value(), run.value(), incident.value(),
        fields);
    metrics.count(MetricLines.FIELD_CHECK_OVERRIDES, fields,
        Map.of("workspaceId", workspace.value()));
  }
}
