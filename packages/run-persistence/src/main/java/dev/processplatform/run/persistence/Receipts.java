package dev.processplatform.run.persistence;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite o recibo do comando que o autor gravou com a chave
 * na execução, com leitura forte, e {@code null} quando a chave não foi usada
 * nela ou o recibo já expirou (ADR 0032).
 */
public interface Receipts {

  Uni<Receipt> find(WorkspaceId workspace, Actor actor, IdempotencyKey key,
      RunId run);
}
