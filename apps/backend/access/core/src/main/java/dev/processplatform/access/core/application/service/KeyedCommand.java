package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.idempotency.Replay;
import io.smallrye.mutiny.Uni;

/**
 * Um comando com chave de repetição: o recibo é lido antes de tudo, e a falha
 * do comando só é devolvida depois de relê-lo.
 *
 * <p>
 * WHY: a tentativa que perde a corrida pode falhar numa regra que já vê o
 * efeito da ganhadora (nome repetido, versão velha, alvo que não existe mais),
 * e quem repetiu o pedido precisa receber o primeiro resultado.
 *
 * <p>
 * WHY: a resposta guardada só sai depois da permissão atual, para quem perdeu o
 * acesso não a receber de novo. A permissão é só a porta do comando, sem as
 * pré-condições dele, que já veem o efeito da primeira tentativa.
 */
final class KeyedCommand {

  private final Receipts receipts;
  private final ReceiptScope scope;
  private final String requestHash;

  private KeyedCommand(Receipts receipts, ReceiptScope scope,
      String requestHash) {
    this.receipts = receipts;
    this.scope = scope;
    this.requestHash = requestHash;
  }

  static KeyedCommand of(Receipts receipts, Actor actor, CommandKey key) {
    ReceiptScope scope = new ReceiptScope(actor.person().value(), key.key());
    return new KeyedCommand(receipts, scope, key.requestHash());
  }

  static Supplier<Uni<?>> platformAdministration(Actor actor) {
    return () -> Uni.createFrom().voidItem()
        .invoke(actor::requirePlatformAdmin);
  }

  NewReceipt receipt(Object result) {
    return new NewReceipt(scope, requestHash, result);
  }

  /** O comando com resposta: a repetição falha sem a {@code permission}. */
  <T> Uni<Replayable<T>> run(Supplier<Uni<?>> permission,
      Function<Receipt, T> stored, Supplier<Uni<T>> command) {
    Objects.requireNonNull(permission, "permission");
    return answer(receipt -> permission.get()
        .map(allowed -> stored.apply(receipt)), command);
  }

  /** NOTE: a repetição sai com o valor nulo, porque não há o que proteger. */
  <T> Uni<Replayable<T>> runWithoutResponse(Supplier<Uni<T>> command) {
    return answer(receipt -> Uni.createFrom().nullItem(), command);
  }

  private <T> Uni<Replayable<T>> answer(Function<Receipt, Uni<T>> stored,
      Supplier<Uni<T>> command) {
    return repetition(stored).onItem().ifNull()
        .switchTo(() -> Uni.createFrom().deferred(command::get)
            .map(Replayable::executed).onFailure()
            .recoverWithUni(failure -> repetitionOr(stored, failure)));
  }

  private <T> Uni<Replayable<T>> repetitionOr(
      Function<Receipt, Uni<T>> stored, Throwable failure) {
    return repetition(stored).onItem().ifNull().failWith(() -> failure);
  }

  private <T> Uni<Replayable<T>> repetition(
      Function<Receipt, Uni<T>> stored) {
    return Replay.find(receipts, scope, requestHash).onItem().ifNotNull()
        .transformToUni(receipt -> stored.apply(receipt)
            .map(value -> new Replayable<>(value, true)));
  }
}
