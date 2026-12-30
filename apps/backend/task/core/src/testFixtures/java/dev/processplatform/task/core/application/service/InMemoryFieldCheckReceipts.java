package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.task.core.domain.port.out.FieldCheckReceipts;
import io.smallrye.mutiny.Uni;

/**
 * Os recibos das conferências em memória. A reserva vence no instante pedido; o
 * vencimento do recibo com veredito fica com o teste do adaptador.
 */
public class InMemoryFieldCheckReceipts implements FieldCheckReceipts {

  private final Map<ReceiptScope, Receipt> receipts = new ConcurrentHashMap<>();
  private final Map<ReceiptScope, Instant> reservations = new ConcurrentHashMap<>();

  private final Clock clock;
  private RuntimeException writeFailure;

  public InMemoryFieldCheckReceipts() {
    this(Clock.systemUTC());
  }

  public InMemoryFieldCheckReceipts(Clock clock) {
    this.clock = clock;
  }

  /** Faz falhar, daqui em diante, a gravação e a liberação do veredito. */
  public void failWrites(RuntimeException failure) {
    this.writeFailure = failure;
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    return Uni.createFrom()
        .item(() -> expired(scope, clock.instant())
            ? null
            : receipts.get(scope));
  }

  @Override
  public Uni<Boolean> reserve(ReceiptScope scope, String requestHash,
      Instant at) {
    return Uni.createFrom().item(() -> keep(scope, requestHash, at));
  }

  @Override
  public Uni<Void> complete(NewReceipt receipt, Instant at) {
    if (writeFailure != null) {
      return Uni.createFrom().failure(writeFailure);
    }
    reservations.remove(receipt.scope());
    receipts.put(receipt.scope(),
        new Receipt(receipt.requestHash(), receipt.result()));
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> release(ReceiptScope scope, String requestHash) {
    if (writeFailure != null) {
      return Uni.createFrom().failure(writeFailure);
    }
    if (receipts.remove(scope, new Receipt(requestHash, new InProgress()))) {
      reservations.remove(scope);
    }
    return Uni.createFrom().voidItem();
  }

  public Map<ReceiptScope, Receipt> kept() {
    return receipts;
  }

  public void clear() {
    receipts.clear();
    reservations.clear();
    writeFailure = null;
  }

  private boolean keep(ReceiptScope scope, String requestHash, Instant at) {
    if (receipts.containsKey(scope) && !expired(scope, at)) {
      return false;
    }
    receipts.put(scope, new Receipt(requestHash, new InProgress()));
    reservations.put(scope, at.plus(RESERVATION_LIFETIME));
    return true;
  }

  private boolean expired(ReceiptScope scope, Instant at) {
    Instant expiry = reservations.get(scope);
    return expiry != null && !at.isBefore(expiry);
  }
}
