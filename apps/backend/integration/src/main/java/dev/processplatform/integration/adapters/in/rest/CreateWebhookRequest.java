package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O corpo da criação de uma inscrição. {@code enabled} faltando liga a
 * inscrição, como o padrão do serviço.
 */
public record CreateWebhookRequest(@NotNull String name, @NotNull String url,
    @NotNull @Schema(type = SchemaType.ARRAY,
        implementation = WebhookEventName.class) List<String> events,
    Boolean enabled) {
}
