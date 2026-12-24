package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.domain.model.ResolutionReceipt;

/**
 * O recibo da resolução registrada: o incidente, o tipo e o instante do
 * pedido; a mesma chave devolve o mesmo recibo.
 */
public record ResolutionReceiptResponse(String incidentId,
    @Schema(enumeration = {
        "retry", "skip", "confirm",
        "reassign", "fail"}) String kind,
    @Schema(format = "date-time") String requestedAt) {

  static ResolutionReceiptResponse of(ResolutionReceipt receipt) {
    return new ResolutionReceiptResponse(receipt.incident().value(),
        receipt.kind().value(), receipt.requestedAt().toString());
  }
}
