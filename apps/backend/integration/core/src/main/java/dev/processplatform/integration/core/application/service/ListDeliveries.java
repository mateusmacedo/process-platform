package dev.processplatform.integration.core.application.service;

import java.util.Objects;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

/** Lista uma página das entregas de uma inscrição, das mais novas. */
public final class ListDeliveries {

  public static final int PAGE_SIZE = 20;

  public record Command(WorkspaceId workspace, WebhookId webhookId,
      String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(webhookId, "webhookId");
    }
  }

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;
  private final WebhookDeliveries deliveries;

  public ListDeliveries(Grants grants, WebhookSubscriptions subscriptions,
      WebhookDeliveries deliveries) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
  }

  public Uni<DeliveryPage> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> subscriptions
            .find(command.workspace(), command.webhookId())
            .onItem().ifNull().failWith(IntegrationError::notFound)
            .flatMap(subscription -> deliveries.page(command.workspace(),
                command.webhookId(), command.cursor(), PAGE_SIZE)));
  }
}
