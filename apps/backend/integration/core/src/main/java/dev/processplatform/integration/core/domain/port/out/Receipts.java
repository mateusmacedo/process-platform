package dev.processplatform.integration.core.domain.port.out;

import java.time.Instant;

import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os recibos de idempotência, lidos com leitura forte. A gravação é feita junto
 * com a mudança, pelas outras portas.
 *
 * <p>
 * NOTE: {@code find} devolve {@code null} quando não há recibo vivo para a
 * pessoa e a chave.
 */
public interface Receipts {

  Uni<IdempotencyReceipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, Instant now);
}
