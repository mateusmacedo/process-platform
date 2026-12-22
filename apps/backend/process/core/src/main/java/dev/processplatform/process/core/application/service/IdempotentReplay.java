package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Receipt;
import dev.processplatform.process.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * A repetição de um comando com chave de idempotência (ADR 0032): com o
 * recibo do mesmo pedido, o comando não roda de novo e a resposta sai do
 * recibo; com o de outro pedido, a chave foi reusada.
 */
final class IdempotentReplay {

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";

  private IdempotentReplay() {
  }

  /** Emite o recibo do mesmo pedido, ou {@code null} se a chave é nova. */
  static Uni<Receipt> find(Receipts receipts, WorkspaceId workspace,
      CommandContext context) {
    return receipts.find(workspace, context.actor(), context.key())
        .onItem().ifNotNull().transform(receipt -> same(receipt, context));
  }

  private static Receipt same(Receipt receipt, CommandContext context) {
    if (!receipt.answers(context.requestHash())) {
      throw ProcessError.idempotencyKeyReused(KEY_REUSED);
    }
    return receipt;
  }
}
