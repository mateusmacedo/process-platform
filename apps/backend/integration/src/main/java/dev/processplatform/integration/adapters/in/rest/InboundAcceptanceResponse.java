package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O recibo de um evento aceito: o id da mensagem no barramento e o instante da
 * recepção. A repetição com a mesma chave devolve o mesmo recibo.
 */
public record InboundAcceptanceResponse(
    @Schema(required = true) String messageId,
    @Schema(required = true) Instant receivedAt) {
}
