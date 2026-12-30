package dev.processplatform.integration.consumer.adapters.out.rest;

import java.util.Map;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.machine.client.WorkspaceStatusAnswers;
import dev.processplatform.machine.client.WorkspaceStatusClient;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A situação do workspace no {@code access}, com o token de máquina do serviço.
 *
 * <p>
 * WHY: sem repetição imediata. A fila entrega a mensagem de novo, e a entrega
 * de webhook não gasta tentativa.
 */
@ApplicationScoped
public class AccessWorkspaceStatus implements WorkspaceStatusQuery {

  private static final Logger LOG = Logger
      .getLogger(AccessWorkspaceStatus.class);

  private final WorkspaceStatusClient access;
  private final MetricLines metrics = MetricLines.ofThisApplication();

  AccessWorkspaceStatus(@RestClient WorkspaceStatusClient access) {
    this.access = access;
  }

  @Override
  public Uni<Boolean> isDeleted(WorkspaceId workspace) {
    return WorkspaceStatusAnswers
        .isDeleted(access.status(workspace.value(), null))
        .onFailure().invoke(failure -> unavailable(workspace, failure))
        .onFailure()
        .transform(IntegrationError::workspaceStatusUnavailable);
  }

  private void unavailable(WorkspaceId workspace, Throwable failure) {
    LOG.warnf(failure,
        "Workspace status unavailable effect=%s workspaceId=%s",
        "webhook", workspace.value());
    metrics.count(MetricLines.WORKSPACE_STATUS_UNAVAILABLE, 1,
        Map.of("effect", "webhook"));
  }
}
