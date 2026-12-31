package dev.processplatform.access.adapters.out.persistence;

import java.time.Instant;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/** A ação do recibo numa transação e a leitura do cancelamento dela. */
final class ReceiptWrites {

  private ReceiptWrites() {
  }

  static TransactPutItemEnhancedRequest<EnhancedDocument> put(
      NewReceipt receipt) {
    Instant now = Instant.now();
    return TransactPutItemEnhancedRequest.builder(EnhancedDocument.class)
        .item(document(receipt, now)).conditionExpression(absentOrExpired(now))
        .build();
  }

  static EnhancedDocument document(NewReceipt receipt, Instant now) {
    ReceiptImages.Image image = ReceiptImages.of(receipt.result());
    return EnhancedDocument.fromAttributeValueMap(IdempotencyRecord.item(
        AccessTable.receiptKey(receipt.scope()), receipt.requestHash(),
        image.format(), image.fields(), now.plus(Receipts.DEFAULT_LIFETIME)));
  }

  static Expression absentOrExpired(Instant now) {
    return Expression.builder()
        .expression(IdempotencyRecord.ABSENT_OR_EXPIRED)
        .expressionNames(IdempotencyRecord.conditionNames())
        .expressionValues(IdempotencyRecord.conditionValues(now)).build();
  }

  /**
   * O {@link #settling} da gravação que confere a revisão lida: só o recibo é
   * resolvido aqui, e a disputa dos demais itens segue para
   * {@link AccessTable#refusingStaleTransaction}, que responde
   * {@code precondition_failed}.
   */
  static <T> Uni<T> settlingReceipt(Uni<T> write, int action) {
    return write.onFailure(TransactionCanceledException.class)
        .transform(failure -> receiptOnly(failure, action));
  }

  private static Throwable receiptOnly(Throwable failure, int action) {
    if (failure instanceof TransactionCanceledException canceled
        && receiptTaken(canceled, action)) {
      return new ReceiptContended(canceled);
    }
    return failure;
  }

  private static boolean receiptTaken(TransactionCanceledException canceled,
      int action) {
    return TransactionActions.refusedAt(canceled, action)
        || AccessTable.disputedAt(canceled, action);
  }

  /**
   * Lê o cancelamento de uma transação que leva o recibo na posição
   * {@code action}, antes de qualquer outra leitura dele.
   *
   * <p>
   * NOTE: a recusa ou a disputa no item do recibo é outra tentativa com a mesma
   * chave; a disputa em outro item é um conflito comum, para tentar de novo.
   */
  static <T> Uni<T> settling(Uni<T> write, int action) {
    return write.onFailure(TransactionCanceledException.class)
        .transform(failure -> settled(failure, action));
  }

  private static Throwable settled(Throwable failure, int action) {
    if (!(failure instanceof TransactionCanceledException canceled)) {
      return failure;
    }
    if (receiptTaken(canceled, action)) {
      return new ReceiptContended(canceled);
    }
    if (TransactionActions.disputed(canceled)) {
      return AccessError.conflict(AccessTable.DISPUTED);
    }
    return canceled;
  }
}
