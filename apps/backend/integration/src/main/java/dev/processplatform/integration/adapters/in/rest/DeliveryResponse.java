package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.integration.core.domain.model.WebhookDelivery;

/**
 * Uma entrega na API: o estado da última tentativa, sem o corpo enviado. Os
 * campos da última tentativa vêm {@code null} até a primeira, e
 * {@code nextAttemptAt} vem {@code null} depois do estado final.
 */
public record DeliveryResponse(String id, String eventId, String eventType,
    String state, int attempts, @Schema(nullable = true) Integer lastStatusCode,
    @Schema(nullable = true) String lastResponseSummary,
    @Schema(nullable = true) String signature,
    @Schema(nullable = true) Instant nextAttemptAt, Instant createdAt) {

  static DeliveryResponse of(WebhookDelivery delivery) {
    return new DeliveryResponse(delivery.id().value(), delivery.eventId(),
        delivery.eventType().value(), delivery.state().value(),
        delivery.attempts(), delivery.lastStatusCode(),
        delivery.lastResponseSummary(), delivery.signature(),
        delivery.nextAttemptAt(), delivery.createdAt());
  }
}
