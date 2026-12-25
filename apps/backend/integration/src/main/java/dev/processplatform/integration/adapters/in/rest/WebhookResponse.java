package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * A inscrição na API. O {@code secret} só existe na resposta da criação, e só
 * na
 * primeira vez: o campo some das outras respostas (ADR 0048).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookResponse(String id, String name, String url,
    @Schema(type = SchemaType.ARRAY,
        implementation = WebhookEventName.class) List<String> events,
    boolean enabled, boolean removalPending,
    long revision, Instant createdAt, Instant updatedAt, String secret) {

  static WebhookResponse of(WebhookSubscription subscription) {
    return of(subscription, null);
  }

  static WebhookResponse of(WebhookSubscription subscription,
      WebhookSecret secret) {
    return new WebhookResponse(subscription.id().value(),
        subscription.definition().name(),
        subscription.definition().url().value(),
        subscription.definition().events().stream()
            .map(WebhookEvent::value).toList(),
        subscription.definition().enabled(), subscription.removalPending(),
        subscription.revision(), subscription.createdAt(),
        subscription.updatedAt(),
        secret == null ? null : secret.reveal());
  }
}
