package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

/**
 * Troca a definição inteira de uma inscrição, se a revisão lida ainda for a
 * gravada (If-Match). O segredo não muda.
 */
public final class ChangeWebhook {

  private static final String OPERATION = "change-webhook";

  public record Command(WorkspaceId workspace, WebhookId webhookId,
      IdempotencyKey idempotencyKey, long expectedRevision, String name,
      String url, List<String> events, Boolean enabled) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(webhookId, "webhookId");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;
  private final Receipts receipts;
  private final Clock clock;
  private final boolean plainHttpAllowed;

  public ChangeWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, Clock clock, boolean plainHttpAllowed) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.plainHttpAllowed = plainHttpAllowed;
  }

  public Uni<WebhookSubscription> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          WebhookDefinition definition = WebhookDefinition.of(command.name(),
              command.url(), command.events(), command.enabled(),
              plainHttpAllowed);
          String fingerprint = definition.fingerprint(OPERATION,
              command.webhookId().value());
          PersonId actor = granted.person();
          return receipts.find(command.workspace(), actor,
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? change(command, actor, definition, fingerprint, now)
                  : replay(command, receipt, fingerprint));
        });
  }

  private Uni<WebhookSubscription> change(Command command, PersonId actor,
      WebhookDefinition definition, String fingerprint, Instant now) {
    return subscriptions.find(command.workspace(), command.webhookId())
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .flatMap(current -> {
          WebhookSubscription changed = current.change(definition, actor, now,
              command.expectedRevision());
          IdempotencyReceipt receipt = IdempotencyReceipt.of(
              command.workspace(), actor, command.idempotencyKey(),
              fingerprint, command.webhookId().value(), now);
          return subscriptions
              .change(changed, command.expectedRevision(), receipt)
              .replaceWith(changed);
        });
  }

  private Uni<WebhookSubscription> replay(Command command,
      IdempotencyReceipt receipt, String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return subscriptions.find(command.workspace(), command.webhookId())
        .onItem().ifNull().failWith(IntegrationError::notFound);
  }
}
