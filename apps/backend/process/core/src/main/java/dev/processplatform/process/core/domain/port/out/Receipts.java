package dev.processplatform.process.core.domain.port.out;

import dev.processplatform.process.core.domain.model.IdempotencyKey;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite o recibo do comando que a pessoa gravou com a chave
 * no workspace, com leitura forte, e {@code null} quando a chave não foi usada
 * ou o recibo já expirou (ADR 0032).
 */
public interface Receipts {

  Uni<Receipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key);
}
