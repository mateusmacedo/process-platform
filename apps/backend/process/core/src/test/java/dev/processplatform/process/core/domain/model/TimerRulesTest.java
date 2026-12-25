package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.defining;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinition.TimerDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class TimerRulesTest {

  private static final String DATE = "2026-12-25T10:00Z";
  private static final String DURATION = "PT1H";
  private static final String CYCLE = "R3/PT10M";

  private static List<ValidationIssue> of(Node node) {
    return EventRules.of(graph(List.of(node), List.of())
        .withDeclarations(ErrorGraphs.declarations()), node);
  }

  private static TimerDefinition timer(String date, String duration,
      String cycle) {
    return new TimerDefinition("d", date, duration, cycle, List.of(),
        Map.of());
  }

  private static Node boundary(EventDefinition... definitions) {
    return defining(exception("b", "t"), definitions);
  }

  static Stream<Arguments> times() {
    return Stream.of(
        Arguments.of(timer(DATE, null, null), null),
        Arguments.of(timer(null, DURATION, null), null),
        Arguments.of(timer(DATE, " ", " "), null),
        Arguments.of(timer(null, null, null), "timer-without-time"),
        Arguments.of(timer(" ", "", null), "timer-without-time"),
        Arguments.of(timer(DATE, DURATION, null), "timer-with-many-times"),
        Arguments.of(timer(DATE, DURATION, CYCLE), "timer-with-many-times"),
        Arguments.of(timer(null, DURATION, CYCLE), "timer-with-many-times"),
        Arguments.of(timer(null, null, CYCLE), "timer-cycle-interrupting"));
  }

  @ParameterizedTest
  @MethodSource("times")
  void asksForOneTimeThatTheExecutionFires(TimerDefinition timer,
      String code) {
    List<String> expected = code == null
        ? List.of()
        : List.of(code + ":b:d");

    assertEquals(expected, keys(of(boundary(timer))));
  }

  @Test
  void saysWhatToWriteInEachCase() {
    assertEquals(
        "b: indique a data, a duração ou a repetição do evento de tempo.",
        messageOf(timer(null, null, null)));
    assertEquals("b: o evento de tempo aceita só um entre a data, a duração e "
        + "a repetição.", messageOf(timer(DATE, DURATION, null)));
  }

  @Test
  void warnsThatTheInterruptingBoundaryUsesOnlyTheFirstOccurrence() {
    ValidationIssue issue = of(boundary(timer(null, null, CYCLE))).get(0);

    assertFalse(issue.isError());
    assertEquals("b: a borda interrompe a atividade, e só a primeira "
        + "ocorrência da repetição vale; para repetir, use uma borda que não "
        + "interrompe.", issue.message());
  }

  @Test
  void acceptsTheCycleOnTheBoundaryThatDoesNotInterrupt() {
    Node reminder = boundary(timer(null, null, CYCLE))
        .with(NodeField.INTERRUPTING, false);

    assertEquals(List.of(), of(reminder));
  }

  private static String messageOf(TimerDefinition timer) {
    ValidationIssue issue = of(boundary(timer)).get(0);
    assertTrue(issue.isError());
    assertEquals("eventDefinitions", issue.field());
    return issue.message();
  }

  @Test
  void refusesASecondTimeOnTheSameBoundary() {
    List<ValidationIssue> issues = of(
        boundary(TimerDefinition.after("d1", DURATION),
            TimerDefinition.at("d2", DATE)));

    assertEquals(List.of("repeated-timer-definition:b:d2"), keys(issues));
    assertEquals("b: uma borda tem um só tempo; use outro evento de borda para "
        + "o segundo.", issues.get(0).message());
  }

  @ParameterizedTest
  @EnumSource(names = {"END", "THROW_EVENT", "WAIT_EVENT"})
  void onlyABoundaryTakesATime(NodeKind kind) {
    Node node = node("x", kind).with(NodeField.EVENT_DEFINITIONS,
        List.of(TimerDefinition.after("d", DURATION)));

    List<ValidationIssue> issues = of(node);

    assertEquals(List.of("event-definition-not-allowed:x:d"), keys(issues));
    assertEquals("x: este bloco não aceita definição de tempo.",
        issues.get(0).message());
  }

  @Test
  void aTimeCarriesNoData() {
    Node capturing = boundary(TimerDefinition.after("d", DURATION))
        .with(NodeField.EVENT_OUTPUTS,
            List.of(new EventOutput("d", "tempo")));
    Node throwing = defining(node("x", NodeKind.THROW_EVENT),
        TimerDefinition.after("d", DURATION)).with(NodeField.EVENT_INPUTS,
            List.of(new EventInput("d",
                List.of(new DataMapping("m", "motivo", "\"x\"")))));

    ValidationIssue captured = of(capturing).get(0);
    ValidationIssue thrown = of(throwing).get(1);

    assertEquals("event-output-without-structure:b:d", captured.key());
    assertEquals("b: sem um evento com estrutura de dados, nada é capturado.",
        captured.message());
    assertEquals("event-input-without-structure:x:d", thrown.key());
    assertEquals("x: o tempo lançado não tem estrutura de dados a preencher.",
        thrown.message());
  }
}
