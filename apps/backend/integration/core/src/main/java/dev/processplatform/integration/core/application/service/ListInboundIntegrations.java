package dev.processplatform.integration.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import io.smallrye.mutiny.Uni;

/**
 * Lista as integrações de entrada do workspace, com a permissão de
 * administração.
 */
public final class ListInboundIntegrations {

  private final Grants grants;
  private final InboundIntegrations integrations;

  public ListInboundIntegrations(Grants grants,
      InboundIntegrations integrations) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
  }

  public Uni<List<InboundIntegration>> execute(WorkspaceId workspace) {
    return grants.in(workspace)
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> integrations.listIn(workspace));
  }
}
