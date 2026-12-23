package dev.processplatform.task.adapters.in.rest;

import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.persistence.Receipt;
import dev.processplatform.task.persistence.Receipts;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * NOTE: cada pedido de escrita na tarefa passa por aqui (ADR 0032). Primeiro a
 * permissão que o caso de uso exige (a constante {@code REQUIRED} dele, ADR
 * 0033), para quem a perdeu não receber de novo a resposta guardada. Depois, o
 * recibo da chave de quem pede, na tarefa: com o mesmo pedido,
 * a resposta sai de novo do recibo, sem gravar nada; com outro pedido,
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

  /** O pedido com a chave dele, para o que não usa o recibo da tarefa. */
  CommandRequest request(String key) {
    return new CommandRequest(new IdempotencyKey(key), incoming.hash(),
        incoming.requestId());
  }

  <T> Uni<T> run(WorkspaceId workspace, TaskPermission required, TaskId task,
      String key, Function<CommandRequest, Uni<T>> command,
      Function<Receipt, Uni<T>> replay) {
    IdempotencyKey idempotencyKey = new IdempotencyKey(key);
    String hash = incoming.hash();
    return grants.in(workspace)
        .invoke(granted -> granted.require(required))
        .flatMap(granted -> receipts.find(workspace,
            Actor.of(granted.person()), idempotencyKey, task))
        .flatMap(receipt -> answer(receipt, hash, () -> command
            .apply(new CommandRequest(idempotencyKey, hash,
                incoming.requestId())),
            replay));
  }

  private static <T> Uni<T> answer(Receipt receipt, String hash,
      Supplier<Uni<T>> command, Function<Receipt, Uni<T>> replay) {
    if (receipt == null) {
      return command.get();
    }
    if (!receipt.answers(hash)) {
      return Uni.createFrom()
          .failure(TaskError.idempotencyKeyReused(KEY_REUSED));
    }
    return replay.apply(receipt);
  }
}
