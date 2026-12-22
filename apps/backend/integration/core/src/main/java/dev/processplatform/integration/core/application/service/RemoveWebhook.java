package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.RequestFingerprint;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

/**
 * Exclui uma inscrição em três passos: marca a inscrição, apaga o segredo e
 * apaga a inscrição com a vaga do limite e o recibo, na mesma transação.
 *
 * <p>
 * WHY: se o cofre falhar no meio, a inscrição fica marcada, a entrega deixa de
 * usá-la e a exclusão pode ser repetida com a mesma revisão; apagar primeiro a
 * inscrição deixaria um segredo sem dono.
 */
public final class RemoveWebhook {

  private static final String OPERATION = "remove-webhook";

  public record Command(WorkspaceId workspace, WebhookId webhookId,
      IdempotencyKey idempotencyKey, long expectedRevision) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(webhookId, "webhookId");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;
  private final Receipts receipts;
  private final WebhookSecrets secrets;
  private final Clock clock;

  public RemoveWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, WebhookSecrets secrets, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          String fingerprint = RequestFingerprint.of(OPERATION,
              command.webhookId().value());
          PersonId actor = granted.person();
          return receipts.find(command.workspace(), actor,
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? remove(command, actor, fingerprint, now)
                  : replay(receipt, fingerprint));
        });
  }

  private Uni<Void> remove(Command command, PersonId actor,
      String fingerprint, Instant now) {
    return subscriptions.find(command.workspace(), command.webhookId())
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .flatMap(current -> {
          current.requireRevision(command.expectedRevision());
          WebhookSubscription marked = current.markedForRemoval();
          IdempotencyReceipt receipt = IdempotencyReceipt.of(
              command.workspace(), actor, command.idempotencyKey(),
              fingerprint, command.webhookId().value(), now);
          return subscriptions
              .markRemoval(marked, command.expectedRevision())
              .flatMap(marking -> secrets.remove(command.workspace(),
                  command.webhookId()))
              .flatMap(removed -> subscriptions.remove(marked, receipt));
        });
  }

  private Uni<Void> replay(IdempotencyReceipt receipt, String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return Uni.createFrom().voidItem();
  }
}
