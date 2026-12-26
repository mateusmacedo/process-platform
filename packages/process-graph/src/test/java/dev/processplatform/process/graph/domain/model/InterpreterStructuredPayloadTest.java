package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.cargo;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.customerOf;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.itemOf;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/** O objeto e a lista na carga da mensagem, do erro, da escalação e do sinal. */
class InterpreterStructuredPayloadTest {

  private static final String CUSTOMER = "cliente de fora";
  private static final String ITEMS = "itens de fora";
  private static final Map<String, Object> SENT = Map.of("cliente",
      customerOf("Ana", "Recife"), "itens", List.of(itemOf("caixa-c", 3.0)));

  private static ScriptedExpressions computing(Object customer,
      Object items) {
    return new ScriptedExpressions().returning(CUSTOMER, customer)
        .returning(ITEMS, items);
  }

  private static ScriptedExpressions fitting() {
    return computing(customerOf("Ana", "Recife"),
        List.of(itemOf("caixa-c", 3)));
  }

  private static RunDriver received(Map<String, Object> values) {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pedido", "pedido"), task("next"))
            .withDeclarations(StructureGraphs.withMessage()));
    run.apply(new RunEvent.MessageReceived("r", null, ORDER, values));
    return run;
  }

  /** O nó que lança com o cliente e os itens calculados. */
  private static Node loaded(Node thrower) {
    return thrower.with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-" + thrower.id(), TestActivities
            .mappings("cliente", CUSTOMER, "itens", ITEMS))));
  }

  @Test
  void theReceivedMessageKeepsTheObjectAndTheList() {
    RunDriver run = received(cargo());

    assertEquals(Map.of("pedido.numero", 7.0, "pedido.cliente",
        customerOf("Ana", "Recife"), "pedido.itens",
        List.of(itemOf("caixa-c", 3.0), itemOf("caixa-d", 1.0)),
        "pedido.etiquetas", List.of("frágil", "urgente")), run.values("r"));
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.MessageMismatched.class::isInstance));
  }

  @Test
  void whatDoesNotFitInsideTheMessageIsToldByItsPath() {
    RunDriver run = received(Map.of("cliente",
        Map.of("nome", 5, "endereco", Map.of("cidade", "Recife")), "itens",
        List.of(itemOf("caixa-c", 3), "caixa-d")));

    assertEquals(
        Map.of("pedido.cliente",
            Map.of("endereco", Map.of("cidade", "Recife"))),
        run.values("r"));
    assertEquals(List.of("cliente.nome", "itens[1]"),
        run.effect(RunEffect.MessageMismatched.class).fields());
    assertEquals(List.of("next"), run.refs());
  }

  @Test
  void theSentMessageCarriesTheObjectAndTheList() {
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "cliente", CUSTOMER, "itens", ITEMS))
            .withDeclarations(StructureGraphs.withMessage()),
        fitting());

    assertEquals(SENT, run.effect(RunEffect.MessageSent.class).values());
  }

  @Test
  void aFieldThatAsksForAnObjectRefusesASimpleValueAndTheOpposite() {
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "cliente", CUSTOMER, "itens", ITEMS,
            "numero", CUSTOMER, "etiquetas", "nada"))
            .withDeclarations(StructureGraphs.withMessage()),
        computing(Map.of("nome", "Ana"), "caixa-c").failing("nada",
            "Sem o dado."));

    assertEquals(Map.of("cliente", Map.of("nome", "Ana")),
        run.effect(RunEffect.MessageSent.class).values());
    String text = run.effect(RunEffect.NodeProblem.class).message();
    assertTrue(text.contains("itens: " + RunExpressions.NOT_STRUCTURED));
    assertTrue(text.contains("numero: " + RunExpressions.NOT_A_VALUE));
    assertTrue(text.contains("etiquetas: Sem o dado."));
  }

  @Test
  void theCaughtErrorKeepsTheObjectAndTheList() {
    Node thrower = loaded(ErrorGraphs.throwing("x", "estoque"));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), task("t1"), thrower),
        List.of(link("is", "t1"), link("t1", "x")));
    RunDriver run = RunDriver.started(
        ErrorGraphs.guarded(RunGraphs.subprocess("sp", inner),
            capturing(ErrorGraphs.catching("b", "sp", "estoque"), "falha"))
            .withDeclarations(StructureGraphs.withEvents()),
        fitting());

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(captured("falha"), run.values("b"));
  }

  @Test
  void theCaughtEscalationKeepsTheObjectAndTheList() {
    Node thrower = loaded(EscalationGraphs.throwing("x",
        NodeKind.THROW_EVENT, "atraso"));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), task("t1"), thrower, end("ie")),
        List.of(link("is", "t1"), link("t1", "x"), link("x", "ie")));
    RunDriver run = RunDriver.started(
        ErrorGraphs.guarded(RunGraphs.subprocess("sp", inner), capturing(
            EscalationGraphs.catching("b", "sp", "atraso"), "aviso"))
            .withDeclarations(StructureGraphs.withEvents()),
        fitting());

    run.apply(complete("sp/t1"));

    assertEquals(captured("aviso"), run.values("b"));
  }

  @Test
  void theThrownSignalCarriesTheObjectAndTheList() {
    RunDriver run = RunDriver.started(
        sequence(loaded(SignalGraphs.throwing("x", NodeKind.THROW_EVENT,
            "parada"))).withDeclarations(StructureGraphs.withEvents()),
        fitting());

    assertEquals(SENT, run.effect(RunEffect.SignalThrown.class).values());
  }

  @Test
  void theAwaitedSignalKeepsTheObjectAndTheList() {
    RunDriver run = RunDriver.started(
        sequence(capturing(SignalGraphs.waiting("w", "parada"), "aviso"),
            task("next")).withDeclarations(StructureGraphs.withEvents()));

    run.receive(new RunSignal(SignalGraphs.STOP,
        Map.of("cliente", customerOf("Ana", "Recife"), "itens",
            List.of(itemOf("caixa-c", 3)))));

    assertEquals(captured("aviso"), run.values("w"));
  }

  private static Map<String, Object> captured(String key) {
    return Map.of(key + ".cliente", SENT.get("cliente"), key + ".itens",
        SENT.get("itens"));
  }

  @Test
  void theStepOffersWhatIsInsideTheStructureToTheExpressions() {
    OfferedStep offered = OfferedStep.of(
        sequence(receiving("r", "pedido", "pedido"))
            .withDeclarations(StructureGraphs.withMessage()),
        Semantics.CURRENT, ActivityTypes.none()).getFirst();

    assertEquals(List.of("numero", "cliente", "itens", "etiquetas"),
        offered.data());
    assertEquals(Optional.empty(),
        offered.unknownWithin(List.of("cliente", "endereco", "cidade")));
    assertEquals(Optional.of("cliente.telefone"),
        offered.unknownWithin(List.of("cliente", "telefone")));
  }
}
