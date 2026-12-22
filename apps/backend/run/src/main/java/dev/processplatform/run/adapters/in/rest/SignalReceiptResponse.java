package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.domain.model.SignalReceipt;

/**
 * O recibo do sinal registrado: a ativação, o evento e o instante do
 * registro; a mesma chave devolve o mesmo recibo.
 */
public record SignalReceiptResponse(String activationId, String eventName,
    @Schema(format = "date-time") String receivedAt) {

  static SignalReceiptResponse of(SignalReceipt receipt) {
    return new SignalReceiptResponse(receipt.activation().value(),
        receipt.eventName(), receipt.receivedAt().toString());
  }
}
