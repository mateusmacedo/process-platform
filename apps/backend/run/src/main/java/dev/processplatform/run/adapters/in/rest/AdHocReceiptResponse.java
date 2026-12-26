package dev.processplatform.run.adapters.in.rest;

import dev.processplatform.run.core.domain.model.IdempotencyKey;

/**
 * O recibo do pedido sobre uma tarefa avulsa: o identificador dele, que a
 * linha do tempo da execução também traz; a mesma chave devolve o mesmo
 * recibo.
 */
public record AdHocReceiptResponse(String requestId) {

  static AdHocReceiptResponse of(IdempotencyKey requestId) {
    return new AdHocReceiptResponse(requestId.value());
  }
}
