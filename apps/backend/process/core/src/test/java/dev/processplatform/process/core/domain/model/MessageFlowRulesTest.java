package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestCollaborations.at;
import static dev.processplatform.process.core.domain.model.TestCollaborations.declaring;
import static dev.processplatform.process.core.domain.model.TestCollaborations.flow;
import static dev.processplatform.process.core.domain.model.TestCollaborations.pool;
import static dev.processplatform.process.core.domain.model.TestCollaborations.store;
import static dev.processplatform.process.core.domain.model.TestCollaborations.supplier;
import static dev.processplatform.process.core.domain.model.TestCollaborations.using;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.VersionRef;

/**
 * As regras de conexão do fluxo de mensagem. Os desenhos têm um bloco de cada
 * tipo, com o nome do tipo como id.
 */
class MessageFlowRulesTest {

  private static final String SELLER = "p-vendas";
  private static final String POOL = "pool";
  private static final Graph EVERY_KIND = everyKind();
  private static final CollaborationReferences SELLING = CollaborationReferences
      .of(List.of(), PublishedGraphs
          .of(Map.of(new VersionRef("process-7", 2), EVERY_KIND)));

  private static Graph everyKind() {
    List<Node> nodes = new ArrayList<>();
    for (NodeKind kind : NodeKind.values()) {
      nodes.add(node(kind.value(), kind));
    }
    Graph inner = graph(List.of(node("aprovar", NodeKind.APPROVAL)),
        List.of());
    nodes.add(node("compra", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        inner));
    return graph(nodes, List.of())
        .withLanes(List.of(new Lane("raia", "Compras")));
  }

  private static List<ValidationIssue> of(MessageFlow... flows) {
    return MessageFlowRules.of(declaring(EVERY_KIND, List.of(store(),
        supplier(), using(SELLER, "process-7", 2)), flows), SELLING);
  }

  private static MessageFlow.End end(String participant, String element) {
    return POOL.equals(element)
        ? pool(participant)
        : at(participant, element);
  }

  /**
   * A Table 7.4 do BPMN, célula por célula: a linha é a origem e a coluna, o
   * destino. O intermediário é o de lançamento na origem e o de captura no
   * destino.
   */
  @ParameterizedTest
  @CsvSource({
      "start,       start, false", "start,       pool, false",
      "start,       task, false", "start,       subprocess, false",
      "start,       wait-event, false", "start,       end, false",
      "pool,        start, true", "pool,        pool, true",
      "pool,        task, true", "pool,        subprocess, true",
      "pool,        wait-event, true", "pool,        end, false",
      "task,        start, true", "task,        pool, true",
      "task,        task, true", "task,        subprocess, true",
      "task,        wait-event, true", "task,        end, false",
      "subprocess,  start, true", "subprocess,  pool, true",
      "subprocess,  task, true", "subprocess,  subprocess, true",
      "subprocess,  wait-event, true", "subprocess,  end, false",
      "throw-event, start, true", "throw-event, pool, true",
      "throw-event, task, true", "throw-event, subprocess, true",
      "throw-event, wait-event, true", "throw-event, end, false",
      "end,         start, true", "end,         pool, true",
      "end,         task, true", "end,         subprocess, true",
      "end,         wait-event, true", "end,         end, false"})
  void followsEachCellOfTheConnectionTable(String from, String to,
      boolean allowed) {
    List<ValidationIssue> issues = of(
        flow("mf", end("p-loja", from), end(SELLER, to)));

    assertEquals(allowed, issues.isEmpty(), () -> keys(issues).toString());
    for (ValidationIssue issue : issues) {
      assertEquals("message-flow-end-not-allowed", issue.code());
    }
  }

  @ParameterizedTest
  @EnumSource(names = {"TASK", "HUMAN_TASK", "APPROVAL", "AUTOMATED_TASK",
      "SEND_MESSAGE", "RECEIVE_TASK", "SUBPROCESS", "FOR_EACH"})
  void anyActivityIsASourceAndATarget(NodeKind kind) {
    assertEquals(List.of(), keys(of(
        flow("sai", at("p-loja", kind.value()), pool("p-fornecedor")),
        flow("chega", pool("p-fornecedor"), at("p-loja", kind.value())))));
  }

  @ParameterizedTest
  @EnumSource(names = {"DECISION", "MERGE", "INCLUSIVE_SPLIT",
      "INCLUSIVE_JOIN", "PARALLEL_SPLIT", "PARALLEL_JOIN", "LOOP", "TIMER",
      "ANNOTATION", "DATA_OBJECT"})
  void refusesGatewaysArtifactsAndTimersOnBothEnds(NodeKind kind) {
    List<ValidationIssue> issues = of(
        flow("sai", at("p-loja", kind.value()), pool("p-fornecedor")),
        flow("chega", pool("p-fornecedor"), at("p-loja", kind.value())));

    assertEquals(List.of("message-flow-end-not-allowed:sai:sourceRef",
        "message-flow-end-not-allowed:chega:targetRef"), keys(issues));
    assertEquals("A origem do fluxo de mensagem \"sai\" é o bloco \""
        + kind.value() + "\" (" + kind.label() + "), e só participante,"
        + " atividade e evento de mensagem se ligam a fluxo de mensagem.",
        issues.get(0).message());
  }

  @Test
  void refusesALaneOnBothEnds() {
    List<ValidationIssue> issues = of(
        flow("sai", at("p-loja", "raia"), pool("p-fornecedor")),
        flow("chega", pool("p-fornecedor"), at("p-loja", "raia")));

    assertEquals(List.of("message-flow-end-not-allowed:sai:sourceRef",
        "message-flow-end-not-allowed:chega:targetRef"), keys(issues));
    assertEquals("O destino do fluxo de mensagem \"chega\" é uma raia, e só"
        + " participante, atividade e evento de mensagem se ligam a fluxo de"
        + " mensagem.", issues.get(1).message());
  }

  @Test
  void theStartIsNeverASourceAndTheEndIsNeverATarget() {
    List<ValidationIssue> issues = of(
        flow("sai", at("p-loja", "start"), pool("p-fornecedor")),
        flow("chega", pool("p-fornecedor"), at("p-loja", "end")));

    assertEquals("A origem do fluxo de mensagem \"sai\" é o bloco \"start\""
        + " (Início), que só pode ser o destino de um fluxo de mensagem.",
        issues.get(0).message());
    assertEquals("O destino do fluxo de mensagem \"chega\" é o bloco \"end\""
        + " (Fim), que só pode ser a origem de um fluxo de mensagem.",
        issues.get(1).message());
    assertEquals("sourceRef", issues.get(0).field());
    assertEquals("targetRef", issues.get(1).field());
    assertEquals("chega", issues.get(1).itemId());
    assertTrue(issues.get(0).isError());
  }

  @ParameterizedTest
  @ValueSource(strings = {"wait-event", "exception"})
  void aCaughtEventOnlyReceives(String event) {
    assertEquals(List.of("message-flow-end-not-allowed:sai:sourceRef"),
        keys(of(
            flow("sai", at("p-loja", event), pool("p-fornecedor")),
            flow("chega", pool("p-fornecedor"), at("p-loja", event)))));
  }

  @Test
  void aThrownEventOnlySends() {
    assertEquals(List.of("message-flow-end-not-allowed:chega:targetRef"),
        keys(of(
            flow("sai", at("p-loja", "throw-event"), pool("p-fornecedor")),
            flow("chega", pool("p-fornecedor"),
                at("p-loja", "throw-event")))));
  }

  @ParameterizedTest
  @CsvSource({"task, human-task", "task, start", "end, start",
      "throw-event, wait-event", "pool, task", "task, pool", "pool, pool"})
  void neverConnectsTwoPointsOfTheSamePool(String from, String to) {
    List<ValidationIssue> issues = of(
        flow("mf", end("p-loja", from), end("p-loja", to)));

    assertEquals(List.of("message-flow-same-pool:mf"), keys(issues));
    assertEquals("O fluxo de mensagem \"mf\" liga dois pontos do mesmo"
        + " participante, e ele só liga participantes diferentes.",
        issues.get(0).message());
  }

  @Test
  void aStartReceivesMoreThanOneFlow() {
    assertEquals(List.of(), keys(of(
        flow("a", pool("p-fornecedor"), at("p-loja", "start")),
        flow("b", at(SELLER, "end"), at("p-loja", "start")))));
  }

  @Test
  void limitsNoQuantityOfFlowsOfAnElement() {
    List<MessageFlow> flows = new ArrayList<>();
    for (int index = 0; index < 20; index++) {
      flows.add(flow("sai-" + index, at("p-loja", "task"),
          pool("p-fornecedor")));
      flows.add(flow("chega-" + index, pool("p-fornecedor"),
          at("p-loja", "task")));
    }

    assertEquals(List.of(), keys(of(flows.toArray(new MessageFlow[0]))));
  }

  @Test
  void aParticipantIsASourceAndATarget() {
    assertEquals(List.of(), keys(of(
        flow("a", pool("p-loja"), pool("p-fornecedor")),
        flow("b", pool("p-fornecedor"), pool("p-loja")))));
  }

  @Test
  void findsTheElementInsideASubprocess() {
    assertEquals(List.of("message-flow-end-unknown:b:sourceRef"),
        keys(of(
            flow("a", at("p-loja", "compra/aprovar"), pool("p-fornecedor")),
            flow("b", at("p-loja", "compra/sumiu"), pool("p-fornecedor")))));
  }

  @Test
  void refusesTheEndsThatDoNotExist() {
    List<ValidationIssue> issues = of(
        flow("a", pool("sumiu"), pool("sumiu-2")),
        flow("b", at("p-loja", "sumiu"), at("p-fornecedor", "task")));

    assertEquals(List.of("message-flow-end-unknown:a:sourceRef",
        "message-flow-end-unknown:a:targetRef",
        "message-flow-end-unknown:b:sourceRef",
        "message-flow-end-unknown:b:targetRef"), keys(issues));
    assertEquals("A origem do fluxo de mensagem \"a\" é um participante que"
        + " não existe.", issues.get(0).message());
    assertEquals("A origem do fluxo de mensagem \"b\" é um elemento que não"
        + " existe no processo do participante \"Loja\".",
        issues.get(2).message());
    assertEquals("O destino do fluxo de mensagem \"b\" aponta um elemento do"
        + " participante \"Fornecedor\", que não tem processo.",
        issues.get(3).message());
  }

  /** A versão que falta já é problema do participante. */
  @Test
  void doesNotRepeatTheMissingVersionInTheEnd() {
    Graph graph = declaring(EVERY_KIND,
        List.of(store(), using(SELLER, "process-7", 2)),
        flow("mf", at("p-loja", "task"), at(SELLER, "task")));

    assertEquals(List.of(),
        keys(MessageFlowRules.of(graph, CollaborationReferences.none())));
  }

  @Test
  void namesTheFlowWithoutANameByItsId() {
    MessageFlow unnamed = MessageFlow.of("mf-1", " ", pool("p-loja"),
        pool("p-loja"));

    assertTrue(of(unnamed).get(0).message()
        .startsWith("O fluxo de mensagem \"mf-1\" liga"));
  }

  /** O fluxo de mensagem não é ligação do desenho: nenhuma ficha passa. */
  @Test
  void neverEntersTheEdgesOfTheProcess() {
    Graph graph = declaring(EVERY_KIND, List.of(store(), supplier()),
        flow("mf", at("p-loja", "task"), pool("p-fornecedor")));

    assertEquals(EVERY_KIND.edges(), graph.edges());
  }
}
