package dev.processplatform.task.core.domain.port.out;

import java.time.Duration;
import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Os recibos das conferências de campo. A chamada à API do desenho não cabe numa
 * transação, e por isso a chave é reservada antes dela. Uma reserva achada por
 * {@code find} tem como resultado {@link InProgress}.
 */
public interface FieldCheckReceipts extends Receipts {

  /**
   * NOTE: maior que o prazo da conferência; é o que libera a chave de quem caiu
   * no meio da chamada.
   */
  Duration RESERVATION_LIFETIME = Duration.ofSeconds(30);

  /** Falso se a chave já tem reserva ou recibo válido. */
  Uni<Boolean> reserve(ReceiptScope scope, String requestHash, Instant at);

  /** Troca a reserva do mesmo pedido pelo veredito. */
  Uni<Void> complete(NewReceipt receipt, Instant at);

  /** Libera a reserva do pedido que não teve veredito. */
  Uni<Void> release(ReceiptScope scope, String requestHash);

  record InProgress() {

    /** O recibo que uma reserva responde a quem repete o pedido. */
    public static Receipt receipt(String requestHash) {
      return new Receipt(requestHash, new InProgress());
    }
  }
}
