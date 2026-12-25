package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;

import java.util.List;
import java.util.Map;

/** Os desenhos com a chave do pedido ligada aos dados do processo. */
public final class SubscriptionGraphs {

  /** A etapa que grava o número do pedido nos dados. */
  public static final String ASKING = "t";
  /** De onde a chave do pedido vem nestes desenhos. */
  public static final String NUMBER_PATH = "etapas." + ASKING + ".numero";
  public static final String KEY_ID = "key-pedido";
  public static final String PROPERTY_ID = "prop-numero";

  private static final String FIELD_ID = "n";

  private SubscriptionGraphs() {
  }

  /** As mensagens e a chave do pedido, com o vínculo ao dado da etapa. */
  public static Declarations declarations() {
    return subscribing(CorrelationGraphs.orderOnly(),
        subscription("sub", KEY_ID, binding(PROPERTY_ID, NUMBER_PATH)));
  }

  public static Declarations subscribing(Declarations declared,
      CorrelationSubscription... subscriptions) {
    return new Declarations(declared.itemDefinitions(), declared.errors(),
        declared.eventDefinitions(), declared.escalations(),
        declared.signals(), declared.messages(),
        declared.correlationProperties(), declared.correlationKeys(),
        List.of(subscriptions));
  }

  public static CorrelationSubscription subscription(String id, String keyId,
      CorrelationPropertyBinding... bindings) {
    return new CorrelationSubscription(id, keyId, List.of(bindings),
        List.of(), Map.of());
  }

  public static CorrelationPropertyBinding binding(String propertyId,
      String dataPath) {
    return CorrelationPropertyBinding.of(propertyId, dataPath);
  }

  public static Graph sequence(Node... middle) {
    return MessageGraphs.sequence(middle).withDeclarations(declarations());
  }

  /** A tarefa em que uma pessoa informa o número do pedido. */
  public static Node asking() {
    return asking(ASKING);
  }

  public static Node asking(String id) {
    return withFields(task(id), field(FIELD_ID, "number").withKey("numero"));
  }

  public static RunEvent answering(String step, int number) {
    return RunDriver.complete(step, Map.of(FIELD_ID, number));
  }

  /** A execução com o número dado, à espera do pagamento na etapa "r". */
  public static RunDriver waitingFor(int number) {
    return RunDriver
        .started(sequence(asking(), receiving("r", "pago"), task("next")))
        .apply(answering(ASKING, number));
  }

  /** Quem recebe a mensagem publicada pelo nome, entre as execuções dadas. */
  public static MessageCorrelation.Recipients<RunDriver> recipients(
      String message, Map<String, Object> payload, RunDriver... runs) {
    return MessageCorrelation.recipients(payload,
        CorrelationGraphs.awaiting(message, runs),
        new ScriptedExpressions());
  }
}
