package dev.processplatform.integration.adapters.in.rest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * O corpo da criação de uma integração de entrada. {@code target} é obrigatório
 * em {@code CREATE_CARD} e proibido em {@code SIGNAL_RUN} e em
 * {@code PUBLISH_SIGNAL}; essa regra é do domínio.
 * {@code enabled} faltando liga a integração, como nas inscrições de webhook.
 */
public record CreateInboundIntegrationRequest(@NotNull String name,
    @NotNull @Pattern(
        regexp = "CREATE_CARD|SIGNAL_RUN|PUBLISH_SIGNAL") String kind,
    @Valid InboundTargetRequest target, Boolean enabled) {
}
