package dev.processplatform.integration.adapters.in.rest;

import jakarta.validation.constraints.NotNull;

/** O corpo da alteração: o nome e se a integração está ligada. */
public record ChangeInboundIntegrationRequest(@NotNull String name,
    @NotNull Boolean enabled) {
}
