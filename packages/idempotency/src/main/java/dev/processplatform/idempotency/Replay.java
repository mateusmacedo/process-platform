package dev.processplatform.idempotency;

import io.smallrye.mutiny.Uni;

/**
 * NOTE: emite o recibo do mesmo pedido, ou {@code null} quando a chave não foi
 * usada; a chave usada com outra impressão falha com {@code KEY_REUSED}.
 */
public final class Replay {

  private Replay() {
  }

  public static Uni<Receipt> find(Receipts receipts, ReceiptScope scope,
      String requestHash) {
    return receipts.find(scope).onItem().ifNotNull()
        .invoke(found -> requireSameRequest(found, requestHash));
  }

  private static void requireSameRequest(Receipt found, String requestHash) {
    if (!found.requestHash().equals(requestHash)) {
      throw new IdempotencyRefusal(IdempotencyRefusal.Code.KEY_REUSED,
          "A chave de repetição já foi usada em outro pedido");
    }
  }
}
