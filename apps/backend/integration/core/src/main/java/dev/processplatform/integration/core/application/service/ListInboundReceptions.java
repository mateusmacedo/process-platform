package dev.processplatform.integration.core.application.service;

import java.util.Objects;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.ReceptionPage;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.InboundReceptions;
import io.smallrye.mutiny.Uni;

/**
 * Lê uma página das recepções de uma integração de entrada, da mais recente
 * para a
 * mais antiga. O tamanho da página vai de 1 a 100.
 */
public final class ListInboundReceptions {

  static final int MAX_PAGE_SIZE = 100;

  public record Command(WorkspaceId workspace, IntegrationId integrationId,
      int limit, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(integrationId, "integrationId");
    }
  }

  private final Grants grants;
  private final InboundIntegrations integrations;
  private final InboundReceptions receptions;

  public ListInboundReceptions(Grants grants,
      InboundIntegrations integrations, InboundReceptions receptions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
    this.receptions = Objects.requireNonNull(receptions, "receptions");
  }

  public Uni<ReceptionPage> execute(Command command) {
    if (command.limit() < 1 || command.limit() > MAX_PAGE_SIZE) {
      return Uni.createFrom().failure(IntegrationError.invalidInput(
          "O tamanho da página vai de 1 a " + MAX_PAGE_SIZE + "."));
    }
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> integrations
            .find(command.workspace(), command.integrationId()))
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .flatMap(integration -> receptions.latest(command.workspace(),
            command.integrationId(), command.limit(), command.cursor()));
  }
}
