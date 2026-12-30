package dev.processplatform.run.core.application.service;

import java.util.Objects;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/**
 * A chave de uma gravação de migração, com o resumo do pedido e o aviso de que
 * ele foi respondido pelo recibo.
 */
public record MigrationKey(IdempotencyKey key, String requestHash,
    Runnable replayed) {

  public MigrationKey {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(replayed, "replayed");
  }

  ReceiptScope scopeOf(WorkspaceId workspace, Actor actor) {
    return new ReceiptScope(workspace.value() + "/" + actor.value(), key);
  }
}
