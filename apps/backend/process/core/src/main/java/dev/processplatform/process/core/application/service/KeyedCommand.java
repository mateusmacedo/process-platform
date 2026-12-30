package dev.processplatform.process.core.application.service;

import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.idempotency.IdempotencyRefusal;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.idempotency.Replay;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Um comando com chave de idempotência (ADR 0032): o recibo é lido antes do
 * alvo e das precondições, e a falha do comando só é devolvida depois de o
 * reler. A permissão é conferida por quem chama, antes.
 *
 * <p>
 * WHY: a tentativa que perde a corrida pode falhar numa regra que já vê o
 * efeito da ganhadora (nome repetido, revisão velha, alvo que não existe mais),
 * e quem repetiu o pedido precisa receber o primeiro resultado.
 */
final class KeyedCommand {

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";

  private final Receipts receipts;
  private final WorkspaceId workspace;
  private final CommandContext context;
  private final Runnable replayed;

  private KeyedCommand(Receipts receipts, WorkspaceId workspace,
      CommandContext context, Runnable replayed) {
    this.receipts = receipts;
    this.workspace = workspace;
    this.context = context;
    this.replayed = replayed;
  }

  static KeyedCommand of(Receipts receipts, WorkspaceId workspace,
      PersonId actor, CommandKey key) {
    return new KeyedCommand(receipts, workspace, key.contextOf(actor),
        key.replayed());
  }

  /**
   * Emite a resposta guardada ({@code stored}) se a chave já foi usada neste
   * pedido; senão roda o comando, que grava o recibo com o contexto recebido.
   */
  <T> Uni<T> run(Function<Receipt, Uni<T>> stored,
      Function<CommandContext, Uni<T>> command) {
    return receipt().flatMap(found -> found == null
        ? execute(stored, () -> command.apply(context))
        : answer(stored, found));
  }

  private <T> Uni<T> execute(Function<Receipt, Uni<T>> stored,
      Supplier<Uni<T>> command) {
    return Uni.createFrom().deferred(command::get).onFailure()
        .recoverWithUni(failure -> receipt().flatMap(found -> found == null
            ? Uni.createFrom().<T>failure(failure)
            : answer(stored, found)));
  }

  private <T> Uni<T> answer(Function<Receipt, Uni<T>> stored, Receipt found) {
    return stored.apply(found).invoke(value -> replayed.run());
  }

  private Uni<Receipt> receipt() {
    return Replay
        .find(acceptingPathHash(), context.scope(workspace),
            context.requestHash())
        .onFailure(IdempotencyRefusal.class)
        .transform(refusal -> ProcessError.idempotencyKeyReused(KEY_REUSED));
  }

  /**
   * WHY: o recibo gravado antes de o corpo entrar no resumo guarda só o de
   * método e caminho; ele responde como o do mesmo pedido.
   */
  private Receipts acceptingPathHash() {
    return scope -> receipts.find(scope)
        .map(found -> found != null
            && found.requestHash().equals(context.pathHash())
                ? new Receipt(context.requestHash(), found.result())
                : found);
  }
}
