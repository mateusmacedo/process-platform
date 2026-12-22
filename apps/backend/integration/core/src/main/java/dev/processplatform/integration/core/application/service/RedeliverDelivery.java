package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.RequestFingerprint;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

/**
 * Reagenda uma entrega para já, com o mesmo {@code webhook-id}. Só a regra e a
 * escrita do agendamento: quem envia é a função de entrega do
 * `integration-consumer` (ADR 0048).
 *
 * <p>
 * WHY: o reenvio muda o estado da entrega com escrita condicional, e não por
 * uma leitura antes; assim, uma tentativa em andamento não é reagendada por
 * outro pedido que chegou junto.
 */
public final class RedeliverDelivery {

  private static final String OPERATION = "redeliver-webhook-delivery";

  public record Command(WorkspaceId workspace, WebhookId webhookId,
      DeliveryId deliveryId, IdempotencyKey idempotencyKey) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(webhookId, "webhookId");
      Objects.requireNonNull(deliveryId, "deliveryId");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;
  private final WebhookDeliveries deliveries;
  private final Receipts receipts;
  private final Clock clock;

  public RedeliverDelivery(Grants grants, WebhookSubscriptions subscriptions,
      WebhookDeliveries deliveries, Receipts receipts, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<WebhookDelivery> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          String fingerprint = RequestFingerprint.of(OPERATION,
              command.webhookId().value(), command.deliveryId().value());
          PersonId actor = granted.person();
          return receipts.find(command.workspace(), actor,
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? redeliver(command, actor, fingerprint, now)
                  : replay(command, receipt, fingerprint));
        });
  }

  private Uni<WebhookDelivery> redeliver(Command command, PersonId actor,
      String fingerprint, Instant now) {
    return subscriptions.find(command.workspace(), command.webhookId())
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .flatMap(subscription -> {
          if (subscription.removalPending()) {
            throw IntegrationError.removalPending();
          }
          return deliveries
              .find(command.workspace(), command.webhookId(),
                  command.deliveryId())
              .onItem().ifNull().failWith(IntegrationError::notFound)
              .flatMap(current -> {
                WebhookDelivery redelivery = current.redeliver(now);
                IdempotencyReceipt receipt = IdempotencyReceipt.of(
                    command.workspace(), actor, command.idempotencyKey(),
                    fingerprint, command.deliveryId().value(), now);
                return deliveries.reschedule(redelivery, receipt)
                    .replaceWith(redelivery);
              });
        });
  }

  private Uni<WebhookDelivery> replay(Command command,
      IdempotencyReceipt receipt, String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return deliveries
        .find(command.workspace(), command.webhookId(), command.deliveryId())
        .onItem().ifNull().failWith(IntegrationError::notFound);
  }
}
