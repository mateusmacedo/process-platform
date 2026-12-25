package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.message;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Os desenhos com chaves de correlação dos testes e da suíte. */
public final class CorrelationGraphs {

  public static final String PAID = "pedido.pago";
  /** A chave que o pedido e o pagamento levam, de um campo só. */
  public static final String ORDER_KEY = "Pedido";
  public static final String NUMBER = "Número do pedido";
  /** A chave que só o pagamento leva. */
  public static final String STORE_KEY = "Loja";
  public static final String STORE = "Código da loja";

  private CorrelationGraphs() {
  }

  /**
   * O pedido ({@code pedido}, com {@code numero} e {@code cliente}), o
   * pagamento ({@code pago}, com {@code codigo} e {@code loja}) e o
   * cancelamento ({@code cancelado}), que não leva chave.
   */
  public static Declarations declarations() {
    return declaring(
        List.of(
            property("prop-numero", NUMBER, "number",
                RetrievalExpression.of("pedido", "mensagem.numero"),
                RetrievalExpression.of("pago", "mensagem.codigo")),
            property("prop-loja", STORE, "text",
                RetrievalExpression.of("pago", "mensagem.loja"))),
        key("key-pedido", ORDER_KEY, "prop-numero"),
        key("key-loja", STORE_KEY, "prop-loja"));
  }

  /** As mesmas mensagens, só com a chave do pedido. */
  public static Declarations orderOnly() {
    Declarations all = declarations();
    return declaring(all.correlationProperties(),
        all.correlationKeys().getFirst());
  }

  public static Declarations declaring(List<CorrelationProperty> properties,
      CorrelationKey... keys) {
    Declarations messages = MessageGraphs.declarations();
    List<ItemDeclaration> items = new ArrayList<>(
        messages.itemDefinitions());
    items.add(new ItemDeclaration("item-pago",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(
            ActivityField.of("codigo", "Código", ActivityField.Type.NUMBER,
                false),
            ActivityField.of("loja", "Loja", ActivityField.Type.TEXT,
                false))),
        List.of(), Map.of()));
    List<MessageDeclaration> declared = new ArrayList<>(messages.messages());
    declared.add(message("pago", PAID, "item-pago"));
    return new Declarations(items, List.of(), List.of(), List.of(), List.of(),
        declared, properties, List.of(keys));
  }

  public static CorrelationProperty property(String id, String name,
      String type, RetrievalExpression... expressions) {
    return new CorrelationProperty(id, name, type, List.of(expressions),
        List.of(), Map.of());
  }

  public static CorrelationKey key(String id, String name,
      String... properties) {
    return new CorrelationKey(id, name, List.of(properties), List.of(),
        Map.of());
  }

  public static Graph sequence(Node... middle) {
    return MessageGraphs.sequence(middle).withDeclarations(orderOnly());
  }

  /** Envia o pedido com o número dado e espera o pagamento dele. */
  public static RunDriver ordering(int number) {
    return RunDriver.started(
        sequence(sending("m", "pedido", "numero", "n"),
            receiving("r", "pago")),
        new ScriptedExpressions().returning("n", number));
  }

  public static RunEvent received(String step, String message,
      Map<String, Object> values) {
    return new RunEvent.MessageReceived(step, null, message, values);
  }

  /** O pedido com o número dado, recebido na etapa. */
  public static RunEvent order(String step, int number) {
    return received(step, ORDER, Map.of("numero", number));
  }

  /** O pagamento do pedido com o código dado, recebido na etapa. */
  public static RunEvent payment(String step, int code) {
    return received(step, PAID, Map.of("codigo", code));
  }

  /** Quem recebe a mensagem publicada pelo nome, entre as execuções dadas. */
  public static MessageCorrelation.Choice<RunDriver> choose(String message,
      Map<String, Object> payload, RunDriver... runs) {
    return MessageCorrelation.choose(payload, awaiting(message, runs),
        new ScriptedExpressions());
  }

  /** As esperas pela mensagem, entre as execuções dadas. */
  static List<MessageCorrelation.Candidate<RunDriver>> awaiting(
      String message, RunDriver... runs) {
    List<MessageCorrelation.Candidate<RunDriver>> candidates = new ArrayList<>();
    for (RunDriver run : runs) {
      for (RunMessageWait wait : run.messageWaits()) {
        if (wait.awaits(message)) {
          candidates.add(
              new MessageCorrelation.Candidate<>(run, wait.keys()));
        }
      }
    }
    return candidates;
  }
}
