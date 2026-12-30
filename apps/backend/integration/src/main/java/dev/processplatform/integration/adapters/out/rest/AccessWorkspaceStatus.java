package dev.processplatform.integration.adapters.out.rest;

import java.util.Map;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.machine.client.WorkspaceStatusAnswers;
import dev.processplatform.machine.client.WorkspaceStatusClient;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A situação do workspace no {@code access}, com o token de máquina do serviço:
 * quem manda a mensagem de fora não tem sessão de pessoa.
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
    String requestId = (String) MDC.get("requestId");
    return WorkspaceStatusAnswers
        .isDeleted(UnansweredQueries.askedAgain("access",
            () -> access.status(workspace.value(), requestId)))
        .onFailure().invoke(failure -> unavailable(workspace, failure))
        .onFailure()
        .transform(IntegrationError::workspaceStatusUnavailable);
  }

  private void unavailable(WorkspaceId workspace, Throwable failure) {
    LOG.warnf(failure,
        "Workspace status unavailable effect=%s workspaceId=%s",
        "inbound", workspace.value());
    metrics.count(MetricLines.WORKSPACE_STATUS_UNAVAILABLE, 1,
        Map.of("effect", "inbound"));
  }
}
