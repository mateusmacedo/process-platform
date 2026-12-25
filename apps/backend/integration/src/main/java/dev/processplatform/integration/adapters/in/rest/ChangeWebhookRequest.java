package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O corpo da alteração: a definição inteira da inscrição, como nas automações.
 */
public record ChangeWebhookRequest(@NotNull String name, @NotNull String url,
    @NotNull @Schema(type = SchemaType.ARRAY,
        implementation = WebhookEventName.class) List<String> events,
    @NotNull Boolean enabled) {
}
