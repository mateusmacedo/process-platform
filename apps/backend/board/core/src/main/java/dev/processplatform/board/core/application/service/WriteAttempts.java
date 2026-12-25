package dev.processplatform.board.core.application.service;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.WriteDisputes;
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
 * tentativa. O comando que precisou repetir avisa {@link WriteDisputes} uma
 * vez, no fim.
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

  static <T> Uni<T> retrying(WriteDisputes disputes, WriteSubject subject,
      Supplier<Uni<? extends T>> attempt, String busy) {
    return Uni.createFrom().deferred(() -> {
      AtomicInteger attempts = new AtomicInteger();
      return counted(attempt, attempts).onFailure(StaleWrite.class).retry()
          .atMost(ATTEMPTS - 1L).onItemOrFailure()
          .invoke((saved, failure) -> ended(disputes, subject, attempts.get(),
              failure))
          .onFailure(StaleWrite.class)
          .transform(stale -> BoardError.conflict(busy));
    });
  }

  private static <T> Uni<T> counted(Supplier<Uni<? extends T>> attempt,
      AtomicInteger attempts) {
    return Uni.createFrom().deferred(() -> {
      attempts.incrementAndGet();
      return attempt.get();
    });
  }

  private static void ended(WriteDisputes disputes, WriteSubject subject,
      int attempts, Throwable failure) {
    if (attempts > 1) {
      disputes.disputeEnded(new WriteDispute(subject, attempts,
          failure instanceof StaleWrite));
    }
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
