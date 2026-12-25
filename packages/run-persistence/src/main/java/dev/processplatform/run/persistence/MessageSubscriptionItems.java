package dev.processplatform.run.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AwaitedKey;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: a espera de uma mensagem é um item {@code <execução>#<ficha>} na
 * partição {@code WS#<ws>#SUB#message#<nome>}, gravado e apagado na mesma
 * transação da execução, como a inscrição num sinal
 * ({@link SignalSubscriptionItems}); leva a execução e a ativação, o que basta
 * para endereçar a mensagem que chega, e o que a espera exige das chaves de
 * correlação dela, com o dono de cada valor, o que basta para escolher a espera
 * sem ler a execução. A inscrição sem {@code keys} casa só pelo nome.
 */
final class MessageSubscriptionItems {

  private static final String RUN = "runId";
  private static final String ACTIVATION = "activationId";
  private static final String KEYS = "keys";

  private MessageSubscriptionItems() {
  }

  /** As inscrições que a gravação apaga e as que ela cria ou regrava. */
  static List<TransactWriteItem> writes(String table, WorkspaceId workspace,
      ProcessRun run) {
    Stream<TransactWriteItem> released = run.messages().released().stream()
        .map(gone -> deletion(table, keyOf(workspace, run, gone)));
    Stream<TransactWriteItem> added = run.messages().added().stream()
        .map(wait -> insertion(table, itemOf(workspace, run, wait)));
    return Stream.concat(released, added).toList();
  }

  static MessageTarget targetOf(Map<String, AttributeValue> item) {
    return new MessageTarget(new RunId(item.get(RUN).s()),
        new ActivationId(item.get(ACTIVATION).s()));
  }

  /** A espera, com o que ela exige das chaves da mensagem. */
  static Candidate<MessageTarget> candidateOf(
      Map<String, AttributeValue> item) {
    List<RunKeyCriterion> criteria = Optional.ofNullable(item.get(KEYS))
        .map(stored -> CorrelationEntries.awaitedKeys(stored.s()))
        .orElse(List.of()).stream().map(AwaitedKey::criterion).toList();
    return new Candidate<>(targetOf(item), criteria);
  }

  /** Os atributos que dizem a execução e a ativação. */
  static Map<String, AttributeValue> attributesOf(MessageTarget target) {
    return Map.of(RUN, RunTable.text(target.run().value()), ACTIVATION,
        RunTable.text(target.activation().value()));
  }

  private static TransactWriteItem deletion(String table,
      Map<String, AttributeValue> key) {
    return TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table).key(key)).build();
  }

  private static TransactWriteItem insertion(String table,
      Map<String, AttributeValue> item) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)).build();
  }

  private static Map<String, AttributeValue> itemOf(WorkspaceId workspace,
      ProcessRun run, MessageSubscription wait) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(workspace, run, wait));
    item.putAll(attributesOf(
        new MessageTarget(run.id(), new ActivationId(wait.token()))));
    if (!wait.keys().isEmpty()) {
      item.put(KEYS,
          RunTable.text(CorrelationEntries.awaitedKeys(wait.keys())));
    }
    return item;
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      ProcessRun run, MessageSubscription wait) {
    return RunTable.keyOf(
        RunTable.messageSubscribers(workspace, wait.message()),
        run.id().value() + RunTable.SEPARATOR + wait.token());
  }
}
