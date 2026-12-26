package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class EscalationRulesTest {

  private static final EventDefinition LATE = EventDefinition.EscalationDefinition
      .of("d1", "atraso");

  private static List<ValidationIssue> of(Node node,
      Declarations declarations) {
    Graph graph = graph(List.of(node), List.of())
        .withDeclarations(declarations);
    return EventRules.of(graph, node);
  }

  private static List<String> keysOf(Node node) {
    return keys(of(node, EscalationGraphs.declarations()));
  }

  private static Node with(Node node, EventDefinition... definitions) {
    return node.with(NodeField.EVENT_DEFINITIONS, Arrays.asList(definitions));
  }

  private static Node thrower(NodeKind kind, EventDefinition... definitions) {
    return with(node("x", kind), definitions).with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("d1",
            List.of(new DataMapping("m1", "motivo", "\"x\"")))));
  }

  private static Declarations declaring(EscalationDeclaration... escalations) {
    return new Declarations(List.of(), List.of(), List.of(),
        Arrays.asList(escalations));
  }

  @Test
  void acceptsAThrownEscalationOnBothEventsAndItsCaptureEitherWay() {
    assertEquals(List.of(), keysOf(thrower(NodeKind.END, LATE)));
    assertEquals(List.of(), keysOf(thrower(NodeKind.THROW_EVENT, LATE)));
    assertEquals(List.of(), keysOf(with(exception("b", "t"), LATE)));
    assertEquals(List.of(), keysOf(with(exception("b", "t"), LATE)
        .with(NodeField.INTERRUPTING, false)));
  }

  @Test
  void acceptsTheThrowEventWithoutATriggerAsAMilestone() {
    assertEquals(List.of(), keysOf(node("x", NodeKind.THROW_EVENT)));
    assertEquals(List.of(), keysOf(
        node("x", NodeKind.THROW_EVENT).with(NodeField.MILESTONE, "Pago")));
  }

  @Test
  void requiresTheEscalationAndItsCodeToThrow() {
    assertEquals(List.of("missing-escalation-reference:x:d"),
        keysOf(with(node("x", NodeKind.THROW_EVENT),
            EventDefinition.EscalationDefinition.of("d", null))));
    assertEquals(List.of("missing-escalation-code:x:d"),
        keys(of(
            with(node("x", NodeKind.END),
                EventDefinition.EscalationDefinition.of("d", "s")),
            declaring(EscalationGraphs.escalation("s", "Sem", null, null)))));
  }

  @Test
  void refusesAnUnknownEscalation() {
    assertEquals(List.of("unknown-escalation:b:d"),
        keysOf(with(exception("b", "t"),
            EventDefinition.EscalationDefinition.of("d", "nada"))));
  }

  @Test
  void wordsThePayloadProblemsAsOfAnEscalation() {
    Node unfilled = with(node("x", NodeKind.END), LATE)
        .with(NodeField.EVENT_INPUTS,
            List.of(new EventInput("d1", List.of())));
    Node uncaughtStructure = with(exception("b", "t"),
        EventDefinition.EscalationDefinition.of("d", "limite"))
        .with(NodeField.EVENT_OUTPUTS,
            List.of(new EventOutput("d", "aviso")));
    Node filled = thrower(NodeKind.END,
        EventDefinition.EscalationDefinition.of("d1", "limite"));

    assertEquals("x: falta preencher o campo obrigatório \"motivo\" da "
        + "escalação.",
        of(unfilled, EscalationGraphs.declarations()).get(0)
            .message());
    assertEquals(List.of("event-output-without-structure:b:d"),
        keysOf(uncaughtStructure));
    assertEquals(List.of("event-input-without-structure:x:d1"),
        keysOf(filled));
    assertEquals(List.of("event-definition-not-allowed:t:d1"),
        keysOf(with(node("t", NodeKind.TASK), LATE)));
  }

  @Test
  void checksTheDeclarationsOfEscalations() {
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(EventDefinition.EscalationDefinition.of("d", "nada")),
        List.of(EscalationGraphs.escalation("a", " ", "A", null),
            EscalationGraphs.escalation("b", "Atraso", "B", "nada"),
            EscalationGraphs.escalation("c", "Atraso", "C", null)));

    assertEquals(List.of("missing-escalation-name:a",
        "unknown-item-definition:b", "repeated-escalation-name:c",
        "unknown-escalation:d"),
        keys(DeclarationRules.of(graph(List.of(), List.of())
            .withDeclarations(declarations))));
  }

  @Test
  void theCanonicalFormOnlyChangesWhenThereAreEscalations() {
    Declarations none = new Declarations(List.of(), List.of(), List.of());

    assertEquals(
        "{\"errors\":[],\"eventDefinitions\":[],\"itemDefinitions\":[]}",
        CanonicalDeclarations.text(none));
    assertNotEquals(CanonicalDeclarations.text(none), CanonicalDeclarations
        .text(declaring(new EscalationDeclaration("s", "Atraso", "LATE", null,
            List.of(), Map.of()))));
  }
}
