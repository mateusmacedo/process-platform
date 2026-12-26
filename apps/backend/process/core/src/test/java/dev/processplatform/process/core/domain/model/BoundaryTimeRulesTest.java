package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.at;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A data, a duração e a repetição da borda presa à aprovação "t", de chave
 * "atual", que vem depois da aprovação de chave "antes".
 */
class BoundaryTimeRulesTest {

  private static Graph level(Node boundary) {
    return graph(
        List.of(node("s", NodeKind.START),
            node("a", NodeKind.APPROVAL).with(NodeField.KEY, "antes"),
            node("t", NodeKind.APPROVAL).with(NodeField.KEY, "atual"),
            boundary, end("e")),
        List.of(link("s", "a"), link("a", Ports.APPROVED, "t"),
            link("t", Ports.APPROVED, "e"), link("b", "e")));
  }

  private static List<ValidationIssue> of(Node boundary) {
    return of(boundary, new FakeExpressions());
  }

  private static List<ValidationIssue> of(Node boundary,
      ExpressionEngine expressions) {
    return new DataRules(expressions).of(level(boundary), null);
  }

  static Stream<Node> timesThatTheClockReads() {
    return Stream.of(at("b", "t", "2026-12-25T10:00"),
        at("b", "t", " 2026-12-25T10:00:00-03:00 "),
        at("b", "t", "etapas.antes.parecer"), after("b", "t", "PT30M"),
        after("b", "t", "P1M"), after("b", "t", "etapas.antes.parecer"),
        every("b", "t", "R3/PT1H"),
        every("b", "t", " R/2026-12-25T10:00/P7D "),
        every("b", "t", "etapas.antes.parecer"), every("b", "t", " "),
        after("b", "t", " "), after("b", "t", null),
        after("b", null, "30"), node("b", NodeKind.EXCEPTION).attachedTo("t"),
        node("b", NodeKind.TIMER).attachedTo("t"));
  }

  @ParameterizedTest
  @MethodSource("timesThatTheClockReads")
  void acceptsATimeInIsoAndAnExpressionOverWhatCameBefore(Node boundary) {
    assertEquals(List.of(), keys(of(boundary)));
  }

  @Test
  void refusesAConstantThatIsNotATime() {
    List<ValidationIssue> date = of(at("b", "t", "2026-12-25"));
    List<ValidationIssue> duration = of(after("b", "t", "30"));

    assertEquals(List.of("timer-not-iso:b:def-b"), keys(date));
    assertEquals("b: a data precisa estar em ISO 8601, como 2026-12-25T10:00.",
        date.get(0).message());
    assertEquals("eventDefinitions", date.get(0).field());
    assertEquals(
        "b: a duração precisa estar em ISO 8601, como PT30M ou P2D.",
        duration.get(0).message());
  }

  @Test
  void refusesAConstantThatIsNotACycle() {
    ValidationIssue issue = of(every("b", "t", "30")).get(0);

    assertEquals("timer-not-iso:b:def-b", issue.key());
    assertEquals("b: a repetição precisa estar em ISO 8601, como R3/PT1H ou "
        + "R/P1D.", issue.message());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "R0/PT1H | timer-cycle-without-repetition | b: a repetição precisa "
          + "acontecer ao menos uma vez; o número depois do R é o total de "
          + "ocorrências.",
      "R/PT59S | timer-cycle-too-short | b: o intervalo da repetição precisa "
          + "ser de pelo menos 1 minuto."})
  void refusesTheCycleThatNeverHappensAndTheOneTooShort(String cycle,
      String code, String message) {
    List<ValidationIssue> issues = of(every("b", "t", cycle));

    assertEquals(List.of(code + ":b:def-b"), keys(issues));
    assertEquals(message, issues.get(0).message());
    assertEquals("eventDefinitions", issues.get(0).field());
    assertEquals(Severity.ERROR, issues.get(0).severity());
  }

  @Test
  void readsAConstantExpressionBeforeThePublication() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("'PT1H'", " PT1H ").returning("60", 60.0)
        .returning("'uma hora'", "uma hora");

    assertEquals(List.of(), keys(of(after("b", "t", "'PT1H'"), expressions)));
    for (String wrong : List.of("60", "'uma hora'")) {
      assertEquals(List.of("timer-not-iso:b:def-b"),
          keys(of(after("b", "t", wrong), expressions)));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"etapas.nada.x", "etapas.antes.parecer +"})
  void refusesAnExpressionThatNeverGivesATime(String expression) {
    ValidationIssue issue = of(after("b", "t", expression)).get(0);

    assertEquals("timer-expression:b:def-b", issue.key());
    assertEquals(Severity.ERROR, issue.severity());
  }

  @Test
  void theClockStartsBeforeWhatTheActivityProduces() {
    ValidationIssue warning = of(at("b", "t", "etapas.atual.parecer")).get(0);

    assertEquals("timer-expression:b:def-b", warning.key());
    assertEquals(Severity.WARNING, warning.severity());
    assertEquals("b: a data não está em ISO 8601 e é lida como expressão: o "
        + "bloco t pode não ter rodado antes.", warning.message());
  }

  /** O temporizador "w" entre as aprovações "antes" e "depois". */
  private static List<ValidationIssue> ofFlow(String duration) {
    Graph level = graph(
        List.of(node("s", NodeKind.START),
            node("a", NodeKind.APPROVAL).with(NodeField.KEY, "antes"),
            FlowEventGraphs.lasting("w", NodeKind.TIMER, duration),
            node("t", NodeKind.APPROVAL).with(NodeField.KEY, "depois"),
            end("e")),
        List.of(link("s", "a"), link("a", Ports.APPROVED, "w"),
            link("w", "t"), link("t", Ports.APPROVED, "e")));
    return new DataRules(new FakeExpressions()).of(level, null);
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT2H", "etapas.antes.parecer"})
  void theTimeOfTheFlowIsReadLikeTheOneOfABoundary(String duration) {
    assertEquals(List.of(), keys(ofFlow(duration)));
  }

  @ParameterizedTest
  @CsvSource({
      "30, timer-not-iso", "etapas.nada.x, timer-expression",
      "etapas.antes.parecer +, timer-expression"})
  void refusesTheTimeOfTheFlowThatNeverWorks(String duration, String code) {
    ValidationIssue issue = ofFlow(duration).get(0);

    assertEquals(code + ":w:def-w", issue.key());
    assertEquals(Severity.ERROR, issue.severity());
  }

  @Test
  void theFlowWaitsBeforeWhatComesAfterIt() {
    ValidationIssue warning = ofFlow("etapas.depois.parecer").get(0);

    assertEquals("timer-expression:w:def-w", warning.key());
    assertEquals(Severity.WARNING, warning.severity());
  }
}
