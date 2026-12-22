package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * O corpo da alteração: a definição inteira da inscrição, como nas automações.
 */
public record ChangeWebhookRequest(@NotNull String name, @NotNull String url,
    @NotNull List<String> events, @NotNull Boolean enabled) {
}
