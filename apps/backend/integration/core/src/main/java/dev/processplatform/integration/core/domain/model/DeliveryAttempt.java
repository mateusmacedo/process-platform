package dev.processplatform.integration.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma tentativa de envio: a mensagem da fila de entregas e a posição da entrega
 * que ela espera (ADR 0048). A contagem e o instante são os gravados no momento
 * em que a mensagem saiu; quem chega depois e encontra outra posição não faz
 * nada, o que torna a repetição da fila inofensiva.
 */
public record DeliveryAttempt(WorkspaceId workspace, WebhookId webhook,
    DeliveryId delivery, int attempts, Instant dueAt) {

  public DeliveryAttempt {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(webhook, "webhook");
    Objects.requireNonNull(delivery, "delivery");
    Objects.requireNonNull(dueAt, "dueAt");
  }

  public static DeliveryAttempt of(WebhookDelivery delivery) {
    return new DeliveryAttempt(delivery.workspace(), delivery.webhook(),
        delivery.id(), delivery.attempts(), delivery.nextAttemptAt());
  }
}
