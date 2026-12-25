package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.message;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.withBoundary;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.ASKING;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.KEY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.PROPERTY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.asking;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.binding;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscribing;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscription;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.run.core.domain.model.AddressedMessage;

/**
 * O processo que calcula a chave do pedido pelos dados dele: uma pessoa informa
 * o número na etapa "t", a "r" espera o pagamento, e a borda "b" dela recebe a
 * correção do número sem interromper a espera.
 */
final class SubscribedRuns {

  static final String CORRECTED = "pedido.corrigido";
  /** O número da correção, quando ela já chegou, ou o que a pessoa informou. */
  static final String LATEST_NUMBER = "has(etapas.corrigido) ?"
      + " etapas.corrigido.numero : etapas.t.numero";
  /** Depois da correção, um dado que ela não traz. */
  static final String LOST_NUMBER = "has(etapas.corrigido) ?"
      + " etapas.corrigido.cliente : etapas.t.numero";

  private static final String CORRECTION = "corrigido";

  private SubscribedRuns() {
  }

  static Graph correctable(String dataPath) {
    return withBoundary(
        MessageGraphs.sequence(asking(), receiving("r", "pago"),
            task("next")),
        capturing(catching("b", "r", CORRECTION)
            .with(NodeField.INTERRUPTING, false), CORRECTION))
        .withDeclarations(declarations(dataPath));
  }

  /** NOTE: a correção não leva a chave: ela muda o dado de onde a chave vem. */
  private static Declarations declarations(String dataPath) {
    Declarations declared = CorrelationGraphs.orderOnly();
    List<MessageDeclaration> messages = new ArrayList<>(declared.messages());
    messages.add(message(CORRECTION, CORRECTED, "item-pedido"));
    return subscribing(
        new Declarations(declared.itemDefinitions(), List.of(), List.of(),
            List.of(), List.of(), messages, declared.correlationProperties(),
            declared.correlationKeys()),
        subscription("sub", KEY_ID, binding(PROPERTY_ID, dataPath)));
  }

  /** A pessoa informa o número do pedido na etapa. */
  static DecisionInput informing(String activation, int number) {
    return new DecisionInput("e-" + ASKING, "r-1." + activation, activation,
        ASKING, DecisionInput.COMPLETE, List.of(), Map.of("n", number), null,
        null);
  }

  static AddressedMessage correction(String id, String activation,
      int number) {
    return new AddressedMessage(id, "evt-" + id, activation, CORRECTED,
        Map.of("numero", number));
  }

  static AddressedMessage payment(String id, String activation, int code) {
    return new AddressedMessage(id, "evt-" + id, activation,
        CorrelationGraphs.PAID, Map.of("codigo", code));
  }
}
