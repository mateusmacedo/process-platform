package dev.processplatform.process.core.domain.port.out;

import dev.processplatform.idempotency.Receipts;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os recibos das chaves de idempotência (ADR 0032).
 *
 * <p>
 * NOTE: {@code save} é do comando que não mudou nada, sem outra gravação que
 * leve o recibo; o que muda algo grava o recibo na mesma transação, pela porta
 * do agregado. Falha quando a chave já tem recibo válido.
 */
public interface CommandReceipts extends Receipts {

  Uni<Void> save(WorkspaceId workspace, CommandContext context, Object result);
}
