package dev.processplatform.board.adapters.out.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

import software.amazon.awssdk.core.interceptor.Context;
import software.amazon.awssdk.core.interceptor.ExecutionAttributes;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * A disputa medida no teste contra o Floci: as transações de escrita que o
 * serviço manda, as que o DynamoDB cancela e, em cada cancelamento, o motivo e
 * o tipo do item recusado (o começo da {@code sk}: {@code COLUMN},
 * {@code CARD}, {@code RECEIPT}), e o número de ações da maior transação.
 *
 * <p>
 * NOTE: o SDK cria o interceptador pelo construtor sem argumentos, fora do
 * CDI; por isso a contagem é da classe, e o teste zera antes de medir.
 */
public class TransactionMeter implements ExecutionInterceptor {

  static final String SENT = "sent";
  static final String CANCELED = "canceled";
  private static final String NO_REASON = "None";
  private static final Map<String, LongAdder> COUNTS = new ConcurrentHashMap<>();
  private static final AtomicInteger LARGEST = new AtomicInteger();

  static void reset() {
    COUNTS.clear();
    LARGEST.set(0);
  }

  /** As ações da maior transação mandada desde o último {@link #reset()}. */
  static int largest() {
    return LARGEST.get();
  }

  static Map<String, Long> snapshot() {
    Map<String, Long> copy = new HashMap<>();
    COUNTS.forEach((name, count) -> copy.put(name, count.sum()));
    return copy;
  }

  @Override
  public void beforeExecution(Context.BeforeExecution context,
      ExecutionAttributes attributes) {
    if (context.request() instanceof TransactWriteItemsRequest request) {
      count(SENT);
      LARGEST.accumulateAndGet(request.transactItems().size(), Math::max);
    }
  }

  @Override
  public void onExecutionFailure(Context.FailedExecution context,
      ExecutionAttributes attributes) {
    if (context.request() instanceof TransactWriteItemsRequest request
        && canceledBy(context
            .exception()) instanceof TransactionCanceledException canceled) {
      count(CANCELED);
      countReasons(request.transactItems(), canceled.cancellationReasons());
    }
  }

  private static Throwable canceledBy(Throwable failure) {
    Throwable cause = failure;
    while (cause != null && !(cause instanceof TransactionCanceledException)) {
      cause = cause.getCause();
    }
    return cause;
  }

  private static void countReasons(List<TransactWriteItem> items,
      List<CancellationReason> reasons) {
    for (int index = 0; index < reasons.size(); index++) {
      String code = reasons.get(index).code();
      if (code != null && !NO_REASON.equals(code) && index < items.size()) {
        count(code + " " + kindOf(items.get(index)));
      }
    }
  }

  private static String kindOf(TransactWriteItem item) {
    Map<String, AttributeValue> key = keyOf(item);
    AttributeValue sort = key.get("sk");
    return sort == null ? "?" : sort.s().split("#", 2)[0];
  }

  private static Map<String, AttributeValue> keyOf(TransactWriteItem item) {
    if (item.put() != null) {
      return item.put().item();
    }
    if (item.update() != null) {
      return item.update().key();
    }
    if (item.delete() != null) {
      return item.delete().key();
    }
    return item.conditionCheck().key();
  }

  private static void count(String name) {
    COUNTS.computeIfAbsent(name, ignored -> new LongAdder()).increment();
  }
}
