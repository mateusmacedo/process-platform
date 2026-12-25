package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.defining;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.timeout;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** A definição da borda, o modo que cada gatilho aceita e a repetida. */
class BoundaryRulesTest {

  private static final String REPEATED = "repeated-boundary-declaration";

  /**
   * NOTE: o erro "saldo" tem o código do "estoque", e as declarações "sem" têm
   * o código ou o nome em branco.
   */
  private static final Declarations DECLARATIONS = new Declarations(List.of(),
      List.of(
          ErrorGraphs.error("estoque", "SemEstoque", ErrorGraphs.STOCK_CODE,
              null),
          ErrorGraphs.error("saldo", "SemSaldo", ErrorGraphs.STOCK_CODE, null),
          ErrorGraphs.error("credito", "SemCredito", ErrorGraphs.CREDIT_CODE,
              null),
          ErrorGraphs.error("sem", "SemCodigo", " ", null)),
      List.of(),
      List.of(EscalationGraphs.escalation("atraso", "Atraso", "LATE", null)),
      List.of(SignalGraphs.signal("fechado", SignalGraphs.CLOSED, null),
          SignalGraphs.signal("sem", " ", null)),
      List.of(
          MessageGraphs.message("cancelado", MessageGraphs.CANCELLED, null),
          MessageGraphs.message("sem", " ", null)));

  private static Node error(String id, String ref) {
    return ErrorGraphs.catching(id, "t", ref);
  }

  private static Node escalation(String id, String ref) {
    return EscalationGraphs.catching(id, "t", ref);
  }

  private static Node signal(String id, String ref) {
    return SignalGraphs.catching(id, "t", ref);
  }

  private static Node message(String id, String ref) {
    return MessageGraphs.catching(id, "t", ref);
  }

  private static Graph level(Node... boundaries) {
    return graph(List.of(boundaries), List.of())
        .withDeclarations(DECLARATIONS);
  }

  private static List<ValidationIssue> of(Node boundary) {
    return EventRules.of(level(boundary), boundary);
  }

  private static boolean isRepeated(Node boundary, Node first, Node second) {
    return EventRules.of(level(first, second), boundary).stream()
        .anyMatch(issue -> REPEATED.equals(issue.code()));
  }

  @Test
  void refusesABoundaryWithoutAnEvent() {
    List<ValidationIssue> issues = of(exception("b", "t"));

    assertEquals(List.of("boundary-without-definition:b"), keys(issues));
    ValidationIssue missing = issues.get(0);
    assertTrue(missing.isError());
    assertEquals("b: escolha o evento que a borda da atividade captura.",
        missing.message());
    assertEquals("eventDefinitions", missing.field());
  }

  @Test
  void theOldTriggerSaysTheEventOfTheBoundary() {
    assertEquals(List.of(), of(timeout("b", "t", hours(1))));
    assertEquals(List.of(), of(exception("b", "t")
        .with(NodeField.EXCEPTION_TRIGGER, "error")));
  }

  @Test
  void anUnknownReferenceIsOnlyAnUnknownReference() {
    Node boundary = exception("b", "t").with(NodeField.EVENT_DEFINITION_REFS,
        List.of("nada"));

    assertEquals(List.of("unknown-event-definition:b:nada"),
        keys(of(boundary)));
  }

  static Stream<Node> capturesOfEitherMode() {
    return Stream.of(escalation("b", "atraso"), escalation("b", null),
        signal("b", "fechado"), message("b", "cancelado"),
        after("b", "t", "PT1H"));
  }

  @ParameterizedTest
  @MethodSource("capturesOfEitherMode")
  void acceptsTheOtherTriggersInBothModes(Node boundary) {
    assertEquals(List.of(), keys(of(boundary)));
    assertEquals(List.of(), keys(of(nonInterrupting(boundary))));
  }

  @Test
  void anErrorAmongOtherTriggersStillRequiresTheInterruption() {
    Node boundary = defining(exception("b", "t"),
        EventDefinition.SignalDefinition.of("d1", "fechado"),
        EventDefinition.ErrorDefinition.of("d2", "estoque"));

    assertEquals(List.of(), keys(of(boundary)));
    assertEquals(List.of("non-interrupting-error-boundary:b"),
        keys(of(nonInterrupting(boundary))));
  }

  static Stream<Arguments> repeatedPairs() {
    return Stream.of(
        Arguments.of(error("a", "estoque"), error("b", "estoque")),
        Arguments.of(error("a", "estoque"), error("b", "saldo")),
        Arguments.of(error("a", null), error("b", null)),
        Arguments.of(error("a", null), error("b", "sem")),
        Arguments.of(escalation("a", null), escalation("b", null)),
        Arguments.of(escalation("a", "atraso"),
            nonInterrupting(escalation("b", "atraso"))),
        Arguments.of(nonInterrupting(escalation("a", "atraso")),
            escalation("b", "atraso")),
        Arguments.of(signal("a", "fechado"), signal("b", "fechado")),
        Arguments.of(signal("a", null), signal("b", null)),
        Arguments.of(message("a", "cancelado"), message("b", "cancelado")));
  }

  @ParameterizedTest
  @MethodSource("repeatedPairs")
  void refusesTheSameDeclarationTwiceWhenOneInterrupts(Node first,
      Node second) {
    assertTrue(isRepeated(second, first, second));
    assertFalse(isRepeated(first, first, second));
  }

  @Test
  void saysWhichBoundaryAlreadyCapturesTheDeclaration() {
    Node second = error("b", "estoque");

    ValidationIssue repeated = issue(
        EventRules.of(level(error("a", "estoque"), second), second),
        REPEATED + ":b:def-b");

    assertTrue(repeated.isError());
    assertEquals("b: o evento de borda \"a\" já captura a mesma declaração de "
        + "erro nesta atividade, e um dos dois a interrompe; deixe só um.",
        repeated.message());
    assertEquals("eventDefinitions", repeated.field());
  }

  static Stream<Arguments> distinctPairs() {
    return Stream.of(
        Arguments.of(error("a", "estoque"), error("b", "credito")),
        Arguments.of(error("a", null), error("b", "estoque")),
        Arguments.of(error("a", null), escalation("b", null)),
        Arguments.of(error("a", "nada"), error("b", "nada")),
        Arguments.of(escalation("a", "nada"), escalation("b", "nada")),
        Arguments.of(nonInterrupting(escalation("a", "atraso")),
            nonInterrupting(escalation("b", "atraso"))),
        Arguments.of(signal("a", "sem"), signal("b", "sem")),
        Arguments.of(signal("a", "nada"), signal("b", "nada")),
        Arguments.of(message("a", "sem"), message("b", "sem")),
        Arguments.of(message("a", null), message("b", null)),
        Arguments.of(after("a", "t", "PT1H"), after("b", "t", "PT1H")),
        Arguments.of(ErrorGraphs.catching("a", "u", "estoque"),
            error("b", "estoque")),
        Arguments.of(ErrorGraphs.catching("a", null, "estoque"),
            error("b", "estoque")));
  }

  @ParameterizedTest
  @MethodSource("distinctPairs")
  void acceptsWhatDoesNotDependOnTheOrderOfTheDrawing(Node first,
      Node second) {
    assertFalse(isRepeated(second, first, second));
  }
}
