package dev.playground.integration.adapters.in.rest;

import jakarta.validation.constraints.NotNull;
import java.util.List;

/** O corpo da alteração: a definição inteira da inscrição, como nas automações. */
public record ChangeWebhookRequest(@NotNull String name, @NotNull String url,
    @NotNull List<String> events, @NotNull Boolean enabled) {
}
