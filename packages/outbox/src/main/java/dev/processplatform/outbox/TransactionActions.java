package dev.processplatform.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * As ações com condição que as três libs de persistência põem numa
 * {@code TransactWriteItems} (ADR 0032) e a leitura da recusa: qual ação
 * teve a condição recusada e se outra transação disputou os mesmos itens.
 */
public final class TransactionActions {

  static final String ABSENT = "attribute_not_exists(pk)";
  private static final String SAME_REVISION = "#revision = :revision";
  private static final String CONDITION_FAILED = "ConditionalCheckFailed";
  private static final String TRANSACTION_CONFLICT = "TransactionConflict";

  private TransactionActions() {
  }

  /** Grava o item, que ainda não pode existir. */
  public static TransactWriteItem putIfAbsent(String table,
      Map<String, AttributeValue> item) {
    return TransactWriteItem.builder().put(put -> put.tableName(table)
        .item(item).conditionExpression(ABSENT)).build();
  }

  /** Grava o item inteiro, só se a revisão gravada ainda for a lida. */
  public static TransactWriteItem putOverRevision(String table,
      Map<String, AttributeValue> item, long read) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)
            .conditionExpression(SAME_REVISION)
            .expressionAttributeNames(Map.of("#revision", "revision"))
            .expressionAttributeValues(
                Map.of(":revision", ItemAttributes.number(read))))
        .build();
  }

  /** Grava o recibo, que não pode existir ou precisa ter vencido. */
  public static TransactWriteItem putIfAbsentOrExpired(String table,
      Map<String, AttributeValue> item, Instant now) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)
            .conditionExpression(IdempotencyRecord.ABSENT_OR_EXPIRED)
            .expressionAttributeNames(IdempotencyRecord.conditionNames())
            .expressionAttributeValues(
                IdempotencyRecord.conditionValues(now)))
        .build();
  }

  /** Se a condição da ação {@code index} da transação foi a que falhou. */
  public static boolean refusedAt(TransactionCanceledException canceled,
      int index) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    return index < reasons.size()
        && CONDITION_FAILED.equals(reasons.get(index).code());
  }

  /**
   * Se outra transação em curso disputou algum item desta: o DynamoDB da AWS
   * cancela com {@code TransactionConflict} quando a outra ainda não
   * terminou, sem ter conferido a condição.
   */
  public static boolean disputed(TransactionCanceledException canceled) {
    for (CancellationReason reason : canceled.cancellationReasons()) {
      if (TRANSACTION_CONFLICT.equals(reason.code())) {
        return true;
      }
    }
    return false;
  }
}
