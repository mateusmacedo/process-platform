package dev.processplatform.process.core.domain.model;

import java.util.Objects;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.ReceiptScope;

/**
 * Quem pede, a chave de idempotência e os dois resumos do pedido, para o recibo
 * reconhecer a repetição.
 *
 * <p>
 * NOTE: {@code requestHash} cobre método, caminho e corpo; {@code pathHash} só
 * método e caminho, o formato dos recibos gravados antes de o corpo entrar, que
 * o código anterior ainda lê.
 */
public record CommandContext(PersonId actor, IdempotencyKey key,
    String requestHash, String pathHash) {

  public CommandContext {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(pathHash, "pathHash");
  }

  /** NOTE: o dono do recibo é a pessoa dentro do workspace. */
  public ReceiptScope scope(WorkspaceId workspace) {
    return new ReceiptScope(workspace.value() + "/" + actor.value(), key);
  }
}
