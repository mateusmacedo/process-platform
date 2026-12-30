package dev.processplatform.process.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import io.smallrye.mutiny.Uni;

/** Os recibos que os fakes gravam junto da mudança, como a transação. */
public class InMemoryReceipts implements CommandReceipts {

  private final Map<String, Receipt> stored = new HashMap<>();

  public void clear() {
    stored.clear();
  }

  public void store(WorkspaceId workspace, CommandContext context,
      Object result) {
    stored.put(key(workspace, context.actor(), context.key()),
        new Receipt(context.requestHash(), result));
  }

  /** O recibo de antes de o corpo entrar no resumo do pedido. */
  public void storeLegacy(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, String methodAndPathHash, Object result) {
    stored.put(key(workspace, actor, key),
        new Receipt(methodAndPathHash, result));
  }

  public Receipt stored(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key) {
    return stored.get(key(workspace, actor, key));
  }

  public boolean has(WorkspaceId workspace, CommandContext context) {
    return stored.containsKey(key(workspace, context.actor(), context.key()));
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    return Uni.createFrom()
        .item(() -> stored.get(scope.owner() + "/" + scope.key().value()));
  }

  @Override
  public Uni<Void> save(WorkspaceId workspace, CommandContext context,
      Object result) {
    return Uni.createFrom().voidItem()
        .invoke(() -> store(workspace, context, result));
  }

  private static String key(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key) {
    return workspace.value() + "/" + actor.value() + "/" + key.value();
  }
}
