package dev.processplatform.board.core.application.service;

import java.util.function.Supplier;

import dev.processplatform.board.core.BoardError;
import io.smallrye.mutiny.Uni;

/**
 * Tentativas de um comando cuja gravação encontra o agregado mudado por outro
 * pedido entre a leitura e a escrita.
 *
 * <p>
 * NOTE: só a recusa da própria gravação, marcada por {@link #stale(Uni)}, faz o
 * comando ler de novo e tentar outra vez, até {@link #ATTEMPTS} vezes; depois
 * disso, ele responde {@code conflict}. A revisão que quem pede mandou e não
 * bate com a lida continua sendo {@code precondition_failed}, sem nova
 * tentativa.
 *
 * <p>
 * WHY: a nova tentativa sai sem pausa. No Floci, uma pausa crescente e
 * sorteada (backoff com jitter) não reduziu as recusas e só somaria espera ao
 * pedido disputado (medida no ADR 0037).
 */
final class WriteAttempts {

  static final int ATTEMPTS = 3;

  private WriteAttempts() {
  }

  static <T> Uni<T> retrying(Supplier<Uni<? extends T>> attempt,
      String busy) {
    return Uni.createFrom().deferred(attempt).onFailure(StaleWrite.class)
        .retry().atMost(ATTEMPTS - 1L).onFailure(StaleWrite.class)
        .transform(stale -> BoardError.conflict(busy));
  }

  static <T> Uni<T> stale(Uni<T> write) {
    return write.onFailure(WriteAttempts::isPreconditionFailed)
        .transform(StaleWrite::new);
  }

  private static boolean isPreconditionFailed(Throwable failure) {
    return failure instanceof BoardError error
        && error.code() == BoardError.Code.PRECONDITION_FAILED;
  }

  private static final class StaleWrite extends RuntimeException {

    private static final long serialVersionUID = 1L;

    StaleWrite(Throwable cause) {
      super(cause.getMessage(), cause, false, false);
    }
  }
}
