package dev.processplatform.access.adapters.out.persistence;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import dev.processplatform.access.core.domain.port.out.CommandReceipts;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * NOTE: os recibos em memória, com a mesma condição "ausente ou vencido" da
 * tabela. {@code contendNext} recusa a próxima gravação sem deixar recibo, como
 * a disputa com outra tentativa ainda em andamento.
 */
@Mock
@ApplicationScoped
public class InMemoryReceipts implements CommandReceipts {

  private final Map<ReceiptScope, Stored> stored = new ConcurrentHashMap<>();
  private volatile boolean contended;

  private record Stored(Receipt receipt, Instant expiresAt) {
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    return Uni.createFrom().item(() -> {
      Stored live = live(scope);
      return live == null ? null : live.receipt();
    });
  }

  @Override
  public Uni<Void> save(NewReceipt receipt) {
    return commit(receipt, Uni.createFrom().voidItem());
  }

  public void contendNext() {
    contended = true;
  }

  public void reset() {
    contended = false;
  }

  public <T> Uni<T> commit(NewReceipt receipt, Uni<T> effect) {
    return commit(receipt, effect, result -> true);
  }

  public <T> Uni<T> commit(NewReceipt receipt, Uni<T> effect,
      Predicate<T> changed) {
    return Uni.createFrom().deferred(() -> {
      if (contended || live(receipt.scope()) != null) {
        contended = false;
        return Uni.createFrom().failure(new ReceiptContended(null));
      }
      return effect.invoke(result -> {
        if (changed.test(result)) {
          keep(receipt);
        }
      });
    });
  }

  private void keep(NewReceipt receipt) {
    stored.put(receipt.scope(),
        new Stored(new Receipt(receipt.requestHash(), receipt.result()),
            Instant.now().plus(Receipts.DEFAULT_LIFETIME)));
  }

  private Stored live(ReceiptScope scope) {
    Stored found = stored.get(scope);
    boolean expired = found != null
        && !found.expiresAt().isAfter(Instant.now());
    return expired ? null : found;
  }
}
