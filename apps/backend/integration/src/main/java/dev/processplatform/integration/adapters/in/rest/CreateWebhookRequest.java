package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * O corpo da criação de uma inscrição. {@code enabled} faltando liga a
 * inscrição, como o padrão do serviço.
 */
public record CreateWebhookRequest(@NotNull String name, @NotNull String url,
    @NotNull List<String> events, Boolean enabled) {
}
