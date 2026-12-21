package dev.playground.integration.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.playground.integration.core.domain.model.IntegrationPermission;
import dev.playground.integration.core.domain.model.WebhookSubscription;
import dev.playground.integration.core.domain.model.WorkspaceId;
import dev.playground.integration.core.domain.port.out.Grants;
import dev.playground.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

/** Lista as inscrições do workspace, sem segredo. */
public final class ListWebhooks {

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;

  public ListWebhooks(Grants grants, WebhookSubscriptions subscriptions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
  }

  public Uni<List<WebhookSubscription>> execute(WorkspaceId workspace) {
    return grants.in(workspace)
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> subscriptions.listIn(workspace));
  }
}
