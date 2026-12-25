package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.domain.model.MessageReceipt;

/**
 * O recibo da mensagem registrada: a ativação, o nome e o instante do
 * registro; a mesma chave devolve o mesmo recibo.
 */
public record MessageReceiptResponse(String activationId, String messageName,
    @Schema(format = "date-time") String receivedAt) {

  static MessageReceiptResponse of(MessageReceipt receipt) {
    return new MessageReceiptResponse(receipt.activation().value(),
        receipt.messageName(), receipt.receivedAt().toString());
  }
}
