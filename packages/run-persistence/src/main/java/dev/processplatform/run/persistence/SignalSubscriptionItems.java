package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: a inscrição num sinal é um item {@code <execução>#<ficha>} na partição
 * {@code WS#<ws>#SUB#signal#<nome>} (ou {@code WS#<ws>#SUB#any-signal}),
 * gravado e apagado na mesma transação da execução, para quem difunde o sinal
 * achar os inscritos sem índice novo (ADR 0032 e ADR 0033).
 */
final class SignalSubscriptionItems {

  static final String RUN = "runId";

  private SignalSubscriptionItems() {
  }

  /** As inscrições que a gravação cria e apaga. */
  static List<TransactWriteItem> writes(String table, WorkspaceId workspace,
      ProcessRun run) {
    List<TransactWriteItem> writes = new ArrayList<>();
    for (SignalSubscription released : run.listening().released()) {
      Map<String, AttributeValue> key = keyOf(workspace, run, released);
      writes.add(TransactWriteItem.builder()
          .delete(delete -> delete.tableName(table).key(key)).build());
    }
    for (SignalSubscription added : run.listening().added()) {
      Map<String, AttributeValue> item = new HashMap<>(
          keyOf(workspace, run, added));
      item.put(RUN, RunTable.text(run.id().value()));
      writes.add(TransactWriteItem.builder()
          .put(put -> put.tableName(table).item(item)).build());
    }
    return writes;
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      ProcessRun run, SignalSubscription subscription) {
    return RunTable.keyOf(
        RunTable.signalSubscribers(workspace, subscription.signal()),
        run.id().value() + RunTable.SEPARATOR + subscription.token());
  }
}
