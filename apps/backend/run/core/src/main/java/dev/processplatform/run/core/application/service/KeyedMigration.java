package dev.processplatform.run.core.application.service;

import java.util.function.Function;
import java.util.function.Supplier;
import dev.processplatform.idempotency.IdempotencyRefusal;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.idempotency.Replay;
import dev.processplatform.run.core.RunError;
import io.smallrye.mutiny.Uni;

/**
 * Responde pelo recibo o pedido que já foi feito com a chave, antes de buscar o
 * alvo e de conferir a revisão, e executa o novo. Quem perde a corrida de duas
 * tentativas relê o recibo e responde o resultado de quem ganhou.
 */
final class KeyedMigration {

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";

  private record Interrupted(Throwable failure, Receipt found) {
  }

  private KeyedMigration() {
  }

  static <T> Uni<T> run(Receipts receipts, ReceiptScope scope,
      MigrationKey key, Function<Receipt, Uni<T>> stored,
      Supplier<Uni<T>> command) {
    return receipt(receipts, scope, key).flatMap(found -> found == null
        ? execute(receipts, scope, key, stored, command)
        : answer(key, stored, found));
  }

  private static <T> Uni<T> execute(Receipts receipts, ReceiptScope scope,
      MigrationKey key, Function<Receipt, Uni<T>> stored,
      Supplier<Uni<T>> command) {
    return Uni.createFrom().deferred(command::get).onFailure()
        .recoverWithUni(failure -> receipt(receipts, scope, key)
            .flatMap(found -> found == null
                ? Uni.createFrom().<T>failure(failure)
                : recover(key, stored, new Interrupted(failure, found))));
  }

  // WHY: o conflito diz que outro pedido com a mesma chave gravou antes; outra
  // falha é deste mesmo pedido, que gravou o recibo e termina o que faltou, sem
  // ter havido repetição.
  private static <T> Uni<T> recover(MigrationKey key,
      Function<Receipt, Uni<T>> stored, Interrupted interrupted) {
    return isConflict(interrupted.failure())
        ? answer(key, stored, interrupted.found())
        : stored.apply(interrupted.found());
  }

  private static boolean isConflict(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.CONFLICT;
  }

  private static <T> Uni<T> answer(MigrationKey key,
      Function<Receipt, Uni<T>> stored, Receipt found) {
    return stored.apply(found).invoke(value -> key.replayed().run());
  }

  private static Uni<Receipt> receipt(Receipts receipts, ReceiptScope scope,
      MigrationKey key) {
    return Replay.find(receipts, scope, key.requestHash())
        .onFailure(IdempotencyRefusal.class)
        .transform(refusal -> RunError.idempotencyKeyReused(KEY_REUSED));
  }
}
