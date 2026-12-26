package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.defining;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.cycling;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.dated;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.everyEvent;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.lasting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition.SignalDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinition.TimerDefinition;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/** O temporizador e a espera por evento no meio do fluxo. */
class FlowCatchRulesTest {

  private static List<ValidationIssue> of(Node node) {
    return new GraphValidator(new FakeExpressions()).validate(chain(node));
  }

  @ParameterizedTest
  @EnumSource(names = {"TIMER", "WAIT_EVENT"})
  void acceptsEachTimeOfAnEventDefinition(NodeKind kind) {
    assertEquals(List.of(), of(lasting("w", kind, "PT30M")));
    assertEquals(List.of(), of(dated("w", kind, "2026-12-25T10:00Z")));
    assertEquals(List.of(), of(cycling("w", kind, "R3/PT1H")));
  }

  @ParameterizedTest
  @EnumSource(names = {"TIMER", "WAIT_EVENT"})
  void checksWhatTheTimeSays(NodeKind kind) {
    assertEquals(List.of("timer-not-iso:w:def-w"),
        keys(of(lasting("w", kind, "30"))));
    assertEquals(List.of("timer-cycle-too-short:w:def-w"),
        keys(of(cycling("w", kind, "R/PT1S"))));
    assertEquals(List.of("timer-without-time:w:def-w"),
        keys(of(lasting("w", kind, " "))));
  }

  @ParameterizedTest
  @EnumSource(names = {"TIMER", "WAIT_EVENT"})
  void refusesASecondTime(NodeKind kind) {
    Node twice = defining(node("w", kind), TimerDefinition.after("d1", "PT1H"),
        TimerDefinition.at("d2", "2026-12-25T10:00Z"));

    List<ValidationIssue> issues = of(twice);

    assertEquals(List.of("repeated-timer-definition:w:d2"), keys(issues));
    assertEquals("w: o bloco espera um só tempo; use outro bloco para o "
        + "segundo.", issues.get(0).message());
  }

  @Test
  void theOldTimerKeepsAskingForItsDurationOrDate() {
    assertEquals(List.of("missing-duration:w"),
        keys(of(node("w", NodeKind.TIMER))));
    assertEquals(List.of(),
        of(node("w", NodeKind.TIMER).with(NodeField.DURATION, hours(2))));
  }

  @Test
  void refusesTheOldTimeOfTheTimerTogetherWithTheEvent() {
    Node timer = lasting("w", NodeKind.TIMER, "PT1H");

    List<ValidationIssue> issues = of(
        timer.with(NodeField.DURATION, hours(2)));

    assertEquals(List.of("conflicting-timer-field:w:def-w"), keys(issues));
    assertEquals("w: o tempo já está no evento; apague a duração e a data do "
        + "bloco.", issues.get(0).message());
    assertTrue(issues.get(0).isError());
    assertEquals(List.of("conflicting-timer-field:w:def-w"),
        keys(of(timer.with(NodeField.TIMER_MODE, "until").with(NodeField.UNTIL,
            "2026-12-25T10:00"))));
    assertEquals(List.of(), of(timer.with(NodeField.TIMER_MODE, "duration")));
  }

  @Test
  void aTimerThatRefersToAnUnknownDefinitionOnlySaysSo() {
    Node timer = node("w", NodeKind.TIMER).with(NodeField.EVENT_DEFINITION_REFS,
        List.of("nada"));

    assertEquals(List.of("unknown-event-definition:w:nada"), keys(of(timer)));
  }

  @Test
  void acceptsATimeReferredFromTheProcess() {
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(TimerDefinition.after("prazo", "PT1H")));
    Node wait = node("w", NodeKind.WAIT_EVENT).with(
        NodeField.EVENT_DEFINITION_REFS, List.of("prazo"));

    assertEquals(List.of(), new GraphValidator(new FakeExpressions())
        .validate(chain(wait).withDeclarations(declarations)));
  }

  @Test
  void theWaitSaysWhatItWaitsFor() {
    Node blank = node("w", NodeKind.WAIT_EVENT);

    ValidationIssue missing = issue(of(blank), "missing-event-definition:w");

    assertTrue(missing.isError());
    assertEquals("w: escolha o evento que o bloco espera.", missing.message());
    assertEquals("eventDefinitions", missing.field());
    assertEquals(List.of(),
        of(blank.with(NodeField.EVENT_NAME, "Resposta do cliente")));
  }

  @Test
  void refusesTheDeadlineOfAWaitForATime() {
    Node wait = lasting("w", NodeKind.WAIT_EVENT, "PT1H")
        .with(NodeField.DEADLINE, hours(2));

    ValidationIssue conflict = issue(of(wait), "conflicting-deadline:w");

    assertTrue(conflict.isError());
    assertEquals("w: a espera por um tempo não aceita prazo; apague o prazo da "
        + "espera.", conflict.message());
    assertEquals("deadline", conflict.field());
  }

  @Test
  void acceptsAProcessWithEveryEvent() {
    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(everyEvent());

    assertEquals(List.of(),
        issues.stream().filter(ValidationIssue::isError).toList());
  }

  @Test
  void refusesAnotherEventBesideTheTime() {
    Node wait = defining(node("w", NodeKind.WAIT_EVENT),
        SignalDefinition.of("d1", null), TimerDefinition.after("d2", "PT1H"));

    List<ValidationIssue> issues = of(wait);

    assertEquals(List.of("timer-with-other-events:w:d2"), keys(issues));
    assertEquals("w: a espera por um tempo não aceita outro evento no mesmo "
        + "bloco.", issues.get(0).message());
  }
}
