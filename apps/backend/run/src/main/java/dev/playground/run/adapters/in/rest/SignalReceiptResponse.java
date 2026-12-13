package dev.playground.run.adapters.in.rest;

import dev.playground.run.core.domain.model.SignalReceipt;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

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
