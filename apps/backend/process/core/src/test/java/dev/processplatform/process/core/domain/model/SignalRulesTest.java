package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.signal;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

class SignalRulesTest {

  private static List<ValidationIssue> of(Node node) {
    Graph graph = graph(List.of(node), List.of())
        .withDeclarations(SignalGraphs.declarations());
    return EventRules.of(graph, node);
  }

  private static List<String> keysOf(Node node) {
    return keys(of(node));
  }

  private static Node filled(Node node) {
    return node.with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-" + node.id(),
            List.of(new DataMapping("m1", "motivo", "\"x\"")))));
  }

  private static Declarations declaring(SignalDeclaration... signals) {
    return new Declarations(List.of(), List.of(), List.of(), List.of(),
        Arrays.asList(signals));
  }

  @Test
  void acceptsAThrownSignalOnBothEventsAndItsCapturePoints() {
    assertEquals(List.of(),
        keysOf(filled(throwing("x", NodeKind.END, "parada"))));
    assertEquals(List.of(),
        keysOf(filled(throwing("x", NodeKind.THROW_EVENT, "parada"))));
    assertEquals(List.of(), keysOf(waiting("w", "parada")));
    assertEquals(List.of(), keysOf(waiting("w", null)));
    assertEquals(List.of(), keysOf(catching("b", "t", "fechado")
        .with(NodeField.INTERRUPTING, false)));
  }

  @Test
  void requiresTheSignalToThrow() {
    assertEquals(List.of("missing-signal-reference:x:def-x"),
        keysOf(throwing("x", NodeKind.THROW_EVENT, null)));
  }

  @Test
  void refusesAnUnknownSignal() {
    assertEquals(List.of("unknown-signal:w:def-w"),
        keysOf(waiting("w", "nada")));
  }

  @Test
  void wordsThePayloadProblemsAsOfASignal() {
    Node unfilled = throwing("x", NodeKind.END, "parada")
        .with(NodeField.EVENT_INPUTS,
            List.of(new EventInput("def-x", List.of())));
    Node uncaughtStructure = waiting("w", "fechado").with(
        NodeField.EVENT_OUTPUTS,
        List.of(new EventOutput("def-w", "aviso")));

    assertEquals("x: falta preencher o campo obrigatório \"motivo\" do "
        + "sinal.", of(unfilled).get(0).message());
    assertEquals(List.of("event-output-without-structure:w:def-w"),
        keysOf(uncaughtStructure));
  }

  @Test
  void aWaitThatNamesASignalNeedsNoEventName() {
    Node described = waiting("w", "parada");
    Node blank = node("w", NodeKind.WAIT_EVENT);

    assertFalse(nodeIssues(described).contains("incomplete-eventName:w"));
    assertTrue(nodeIssues(blank).contains("incomplete-eventName:w"));
  }

  private static List<String> nodeIssues(Node node) {
    return keys(NodeRules.of(graph(List.of(node), List.of())
        .withDeclarations(SignalGraphs.declarations()), node));
  }

  @Test
  void checksTheDeclarationsOfSignals() {
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(EventDefinition.SignalDefinition.of("d", "nada")), List.of(),
        List.of(signal("a", " ", null), signal("b", "parada", "nada"),
            signal("c", "parada", null)));

    assertEquals(List.of("missing-signal-name:a", "unknown-item-definition:b",
        "repeated-signal-name:c", "unknown-signal:d"),
        keys(DeclarationRules.of(graph(List.of(), List.of())
            .withDeclarations(declarations))));
  }

  @Test
  void theCanonicalFormOnlyChangesWhenThereAreSignals() {
    Declarations none = new Declarations(List.of(), List.of(), List.of());

    assertEquals(
        "{\"errors\":[],\"eventDefinitions\":[],\"itemDefinitions\":[]}",
        CanonicalDeclarations.text(none));
    assertNotEquals(CanonicalDeclarations.text(none),
        CanonicalDeclarations.text(declaring(new SignalDeclaration("s",
            "parada", null, List.of(), Map.of()))));
  }
}
