package dev.processplatform.access.adapters.out.persistence;

import java.util.UUID;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;

/**
 * NOTE: o recibo de um pedido que ninguém repetiu, para o teste que só olha o
 * efeito da gravação. A chave é nova em cada chamada, porque a tabela de verdade
 * recusa a que já tem recibo.
 */
final class FreshReceipts {

  private FreshReceipts() {
  }

  static NewReceipt receipt() {
    return new NewReceipt(new ReceiptScope("p-test",
        new IdempotencyKey(UUID.randomUUID().toString())), "hash", null);
  }
}
