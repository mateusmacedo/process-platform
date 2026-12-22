package dev.processplatform.board.adapters.in.rest;

import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.persistence.Receipt;
import dev.processplatform.board.persistence.Receipts;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * NOTE: cada pedido de escrita passa por aqui (ADR 0032 e ADR 0037). Primeiro a
 * permissão que o caso de uso exige (a constante {@code REQUIRED} dele, ADR
 * 0033), para quem a perdeu não receber de novo a resposta guardada. Depois, o
 * recibo da chave de quem pede, no workspace: com o mesmo pedido, a resposta
 * sai de novo do recibo, sem gravar nada; com outro pedido,
 * {@code idempotency_key_reused}. Sem recibo, o caso de uso roda com a chave,
 * o hash do pedido e o {@code requestId} como correlação.
 */
@ApplicationScoped
public class Commands {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";
  static final String KEY_FORMAT = "[\\x21-\\x7E]{1,128}";
  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";

  private final Grants grants;
  private final Receipts receipts;
  private final IncomingRequest incoming;

  Commands(Grants grants, Receipts receipts, IncomingRequest incoming) {
    this.grants = grants;
    this.receipts = receipts;
    this.incoming = incoming;
  }

  <T> Uni<T> run(String workspaceId, BoardPermission required, String key,
      Function<CommandRequest, Uni<T>> command,
      Function<Receipt, Uni<T>> replay) {
    return run(workspaceId, Set.of(required), key, command, replay);
  }

  <T> Uni<T> run(String workspaceId, Set<BoardPermission> required,
      String key, Function<CommandRequest, Uni<T>> command,
      Function<Receipt, Uni<T>> replay) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    IdempotencyKey idempotencyKey = new IdempotencyKey(key);
    String hash = incoming.hash();
    return grants.in(workspace)
        .invoke(granted -> required.forEach(granted::require))
        .flatMap(granted -> receipts.find(workspace,
            Actor.of(granted.person()), idempotencyKey))
        .flatMap(receipt -> answer(receipt, hash, () -> command
            .apply(new CommandRequest(idempotencyKey, hash,
                incoming.requestId())),
            replay));
  }

  private static <T> Uni<T> answer(Receipt receipt, String hash,
      Supplier<Uni<T>> command,
      Function<Receipt, Uni<T>> replay) {
    if (receipt == null) {
      return command.get();
    }
    if (!receipt.answers(hash)) {
      return Uni.createFrom()
          .failure(BoardError.idempotencyKeyReused(KEY_REUSED));
    }
    return replay.apply(receipt);
  }
}
