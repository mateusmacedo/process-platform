package dev.processplatform.run.core.application.service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.port.out.MigrationReceipts;
import io.smallrye.mutiny.Uni;

/** Os recibos em memória; o vencimento fica com o teste do adaptador. */
public class InMemoryMigrationReceipts implements MigrationReceipts {

  private final Map<ReceiptScope, Receipt> receipts = new ConcurrentHashMap<>();

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    return Uni.createFrom().item(() -> receipts.get(scope));
  }

  @Override
  public Uni<Void> record(NewReceipt receipt, Instant at) {
    Receipt previous = receipts.putIfAbsent(receipt.scope(), kept(receipt));
    if (previous != null) {
      return Uni.createFrom().failure(
          RunError.conflict("A chave de idempotência já tem um resultado."));
    }
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> complete(NewReceipt receipt, Instant at) {
    receipts.put(receipt.scope(), kept(receipt));
    return Uni.createFrom().voidItem();
  }

  public void clear() {
    receipts.clear();
  }

  private static Receipt kept(NewReceipt receipt) {
    return new Receipt(receipt.requestHash(), receipt.result());
  }
}
