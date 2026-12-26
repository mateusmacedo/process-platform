package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class EventRulesTest {

  private static final EventDefinition STOCK = EventDefinition.ErrorDefinition
      .of("d1", "estoque");
  private static final EventDefinition CREDIT = EventDefinition.ErrorDefinition
      .of("d2", "credito");

  private static final List<DataMapping> REASON = List
      .of(new DataMapping("m1", "motivo", "\"x\""));

  private static List<ValidationIssue> of(Node node) {
    return of(node, ErrorGraphs.declarations());
  }

  private static List<ValidationIssue> of(Node node,
      Declarations declarations) {
    Graph graph = graph(List.of(node), List.of())
        .withDeclarations(declarations);
    return EventRules.of(graph, node);
  }

  private static Node end(EventDefinition... definitions) {
    return node("x", NodeKind.END).with(NodeField.EVENT_DEFINITIONS,
        Arrays.asList(definitions));
  }

  private static Node boundary(EventDefinition... definitions) {
    return exception("b", "t").with(NodeField.EVENT_DEFINITIONS,
        Arrays.asList(definitions));
  }

  private static Node thrown(Node node, EventInput... inputs) {
    return node.with(NodeField.EVENT_INPUTS, Arrays.asList(inputs));
  }

  private static Node caught(Node node, EventOutput... outputs) {
    return node.with(NodeField.EVENT_OUTPUTS, Arrays.asList(outputs));
  }

  @Test
  void acceptsAThrownErrorAndItsCapture() {
    assertEquals(List.of(),
        of(thrown(end(STOCK), new EventInput("d1", REASON))));
    assertEquals(List.of(),
        of(caught(boundary(STOCK), new EventOutput("d1", "falha"))));
    assertEquals(List.of(), of(boundary(STOCK)));
    assertEquals(List.of(), of(task("t")));
  }

  @Test
  void refusesUnknownAndRepeatedReferences() {
    Node node = end().with(NodeField.EVENT_DEFINITION_REFS,
        List.of("nada", "nada"));

    assertEquals(List.of("unknown-event-definition:x:nada",
        "repeated-event-definition:x:nada"), keys(of(node)));
  }

  @Test
  void refusesAContainedDefinitionWithAnUnknownError() {
    List<ValidationIssue> issues = of(
        boundary(EventDefinition.ErrorDefinition.of("d", "nada")));

    assertEquals(List.of("unknown-error:b:d"), keys(issues));
    assertEquals("eventDefinitions", issues.get(0).field());
  }

  @Test
  void refusesAnErrorDefinitionOnABlockThatDoesNotTakeIt() {
    Node waiting = node("w", NodeKind.WAIT_EVENT)
        .with(NodeField.EVENT_DEFINITIONS, List.of(STOCK));

    assertEquals(List.of("event-definition-not-allowed:w:d1"),
        keys(of(waiting)));
  }

  @Test
  void warnsOfAnOldErrorExceptionThatDoesNotInterrupt() {
    Node interrupting = exception("b", "t").with(NodeField.EXCEPTION_TRIGGER,
        "error");
    Node old = interrupting.with(NodeField.INTERRUPTING, false);

    ValidationIssue warning = issue(of(old),
        "non-interrupting-error-exception:b");

    assertEquals(Severity.WARNING, warning.severity());
    assertEquals(List.of(), of(interrupting));
    assertEquals(List.of(),
        of(old.with(NodeField.EXCEPTION_TRIGGER, "timeout")));
  }

  @Test
  void refusesAnErrorBoundaryByTimeOrThatDoesNotInterrupt() {
    Node wrong = boundary(STOCK).with(NodeField.EXCEPTION_TRIGGER, "timeout")
        .with(NodeField.INTERRUPTING, false);

    assertEquals(List.of("conflicting-exception-trigger:b",
        "non-interrupting-error-boundary:b"), keys(of(wrong)));
  }

  @Test
  void refusesAThrownDefinitionWithoutErrorOrCode() {
    Declarations withoutCode = new Declarations(List.of(),
        List.of(ErrorGraphs.error("e", "SemCodigo", " ", null)), List.of());

    assertEquals(List.of("missing-error-reference:x:d"),
        keys(of(end(EventDefinition.ErrorDefinition.of("d", null)))));
    assertEquals(List.of("missing-error-code:x:d"), keys(
        of(end(EventDefinition.ErrorDefinition.of("d", "e")), withoutCode)));
  }

  @Test
  void acceptsTheTerminationOnlyAtAnEnd() {
    EventDefinition all = EventDefinition.TerminateDefinition.of("d9");

    assertEquals(List.of(), of(end(all)));
    assertEquals(List.of("event-definition-not-allowed:b:d9"),
        keys(of(boundary(all))));
    for (NodeKind kind : List.of(NodeKind.THROW_EVENT, NodeKind.WAIT_EVENT)) {
      Node misplaced = node("w", kind).with(NodeField.EVENT_DEFINITIONS,
          List.of(all));
      assertEquals(List.of("event-definition-not-allowed:w:d9"),
          keys(of(misplaced)));
    }
  }

  /** NOTE: a entrada de cada definição existe, também a do término, vazia. */
  @Test
  void theTerminationCarriesNoData() {
    EventDefinition all = EventDefinition.TerminateDefinition.of("d9");
    EventInput reason = new EventInput("d1", REASON);

    assertEquals(List.of(), of(thrown(end(STOCK, all), reason,
        new EventInput("d9", List.of()))));
    assertEquals(List.of("missing-event-input:x:d9"),
        keys(of(thrown(end(STOCK, all), reason))));
    assertEquals(List.of("event-input-without-structure:x:d9"),
        keys(of(thrown(end(all), new EventInput("d9", REASON)))));
  }

  static Stream<Arguments> dataOutOfShape() {
    EventInput reason = new EventInput("d1", REASON);
    EventInput nothing = new EventInput("d2", List.of());
    EventOutput stock = new EventOutput("d1", "falha");
    EventOutput credit = new EventOutput("d2", "credito");
    return Stream.of(
        Arguments.of(thrown(boundary(STOCK), reason),
            List.of("unknown-event-input:b:d1")),
        Arguments.of(thrown(end(STOCK), reason, nothing),
            List.of("unknown-event-input:x:d2")),
        Arguments.of(thrown(end(STOCK), reason, reason),
            List.of("repeated-event-input:x:d1")),
        Arguments.of(thrown(end(STOCK, CREDIT), nothing, reason),
            List.of("event-input-order:x:d1")),
        Arguments.of(thrown(end(STOCK, CREDIT), reason),
            List.of("missing-event-input:x:d2")),
        Arguments.of(
            thrown(end(CREDIT), new EventInput("d2", REASON)),
            List.of("event-input-without-structure:x:d2")),
        Arguments.of(thrown(end(CREDIT), nothing), List.of()),
        Arguments.of(
            thrown(end(STOCK), new EventInput("d1", List.of(
                new DataMapping("m1", "motivo", "\"a\""),
                new DataMapping("m2", "motivo", "\"b\""),
                new DataMapping("m3", "nada", "\"c\"")))),
            List.of("repeated-payload-property:x:m2",
                "unknown-payload-property:x:m3")),
        Arguments.of(thrown(end(STOCK), new EventInput("d1", List.of())),
            List.of("missing-payload-property:x:d1.motivo")),
        Arguments.of(caught(end(STOCK), stock),
            List.of("unknown-event-output:x:d1")),
        Arguments.of(caught(boundary(STOCK), credit),
            List.of("unknown-event-output:b:d2")),
        Arguments.of(caught(boundary(STOCK), stock, stock),
            List.of("repeated-event-output:b:d1")),
        Arguments.of(caught(boundary(STOCK, CREDIT), credit, stock),
            List.of("event-output-order:b:d1")),
        Arguments.of(
            caught(boundary(STOCK), new EventOutput("d1", "Falha!")),
            List.of("event-output-key:b:d1")),
        Arguments.of(caught(boundary(CREDIT), credit),
            List.of("event-output-without-structure:b:d2")),
        Arguments.of(caught(boundary(STOCK, CREDIT), stock),
            List.of("missing-event-output:b:d2")));
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("dataOutOfShape")
  void checksTheDataThrownAndCaughtByTheEvents(Node node,
      List<String> expected) {
    assertEquals(expected, keys(of(node)));
  }
}
