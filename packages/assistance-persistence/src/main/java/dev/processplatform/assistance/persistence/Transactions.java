package dev.processplatform.assistance.persistence;

import java.time.Duration;
import java.util.List;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.TransactionConflictException;

/**
 * A recusa e a disputa das escritas. A disputa se resolve tentando de novo, com
 * pausa; a condição recusada, não.
 */
final class Transactions {

  private static final String CONDITION_FAILED = "ConditionalCheckFailed";
  private static final String CONFLICT = "TransactionConflict";
  private static final int RETRIES = 4;
  private static final Duration FIRST_PAUSE = Duration.ofMillis(50);
  private static final Duration LONGEST_PAUSE = Duration.ofMillis(800);

  private Transactions() {
  }

  static <T> Uni<T> retryingConflicts(Uni<T> write) {
    return write.onFailure(Transactions::isConflict).retry()
        .withBackOff(FIRST_PAUSE, LONGEST_PAUSE).atMost(RETRIES);
  }

  static boolean isConflict(Throwable failure) {
    return failure instanceof TransactionConflictException
        || hasReason(failure, CONFLICT);
  }

  static boolean isRefused(Throwable failure) {
    return hasReason(failure, CONDITION_FAILED);
  }

  /** A condição recusada da escrita nesta posição da transação. */
  static boolean isRefusedAt(Throwable failure, int position) {
    List<CancellationReason> reasons = reasonsOf(failure);
    return position < reasons.size()
        && CONDITION_FAILED.equals(reasons.get(position).code());
  }

  private static boolean hasReason(Throwable failure, String code) {
    return reasonsOf(failure).stream()
        .anyMatch(reason -> code.equals(reason.code()));
  }

  private static List<CancellationReason> reasonsOf(Throwable failure) {
    return failure instanceof TransactionCanceledException canceled
        ? canceled.cancellationReasons()
        : List.of();
  }
}
