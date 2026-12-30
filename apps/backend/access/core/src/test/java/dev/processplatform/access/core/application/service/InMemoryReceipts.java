package dev.processplatform.access.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import dev.processplatform.access.core.domain.port.out.CommandReceipts;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: grava o efeito e o recibo como uma transação só, com a condição
 * "recibo ausente ou vencido". {@code missNext} faz a próxima leitura não ver o
 * recibo, para uma corrida sem threads, e {@code contendNext} recusa a próxima
 * gravação sem deixar recibo, como a disputa com outra tentativa em andamento.
 */
public class InMemoryReceipts implements CommandReceipts {

  Instant now = Instant.parse("2026-12-30T12:00:00Z");
  private final Map<ReceiptScope, Stored> stored = new HashMap<>();
  private final List<NewReceipt> written = new ArrayList<>();
  private boolean unseen;
  private boolean contended;

  private record Stored(Receipt receipt, Instant expiresAt) {
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    return Uni.createFrom().item(() -> {
      if (unseen) {
        unseen = false;
        return null;
      }
      Stored live = live(scope);
      return live == null ? null : live.receipt();
    });
  }

  @Override
  public Uni<Void> save(NewReceipt receipt) {
    return commit(receipt, Uni.createFrom().voidItem());
  }

  <T> Uni<T> commit(NewReceipt receipt, Uni<T> effect) {
    return commit(receipt, effect, result -> true);
  }

  <T> Uni<T> commit(NewReceipt receipt, Uni<T> effect, Predicate<T> changed) {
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

  void missNext() {
    unseen = true;
  }

  void contendNext() {
    contended = true;
  }

  List<NewReceipt> written() {
    return List.copyOf(written);
  }

  private void keep(NewReceipt receipt) {
    written.add(receipt);
    stored.put(receipt.scope(),
        new Stored(new Receipt(receipt.requestHash(), receipt.result()),
            now.plus(Receipts.DEFAULT_LIFETIME)));
  }

  private Stored live(ReceiptScope scope) {
    Stored found = stored.get(scope);
    return found == null || !found.expiresAt().isAfter(now) ? null : found;
  }
}
