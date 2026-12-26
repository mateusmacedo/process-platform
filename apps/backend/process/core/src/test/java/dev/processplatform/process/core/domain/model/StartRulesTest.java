package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.fanning;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinition.TimerDefinition;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

class StartRulesTest {

  private static final CalledProcess CALLED = new CalledProcess("process-2",
      "Cobrança", 3);

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions());

  private List<ValidationIssue> errorsOf(Graph process) {
    return validator.validate(process).stream()
        .filter(ValidationIssue::isError).toList();
  }

  private ValidationIssue issueOf(Node start, String code) {
    return issue(validator.validate(alternatives(start)), code);
  }

  private static Node timed(TimerDefinition timer) {
    return plain("s").with(NodeField.EVENT_DEFINITIONS, List.of(timer));
  }

  private static Node calling() {
    return RunGraphs.subprocess("sp", alternatives(plain("a")))
        .with(NodeField.CALLED, CALLED);
  }

  private static List<ValidationIssue> ofSubprocess(Node... starts) {
    return StartRules.of(alternatives(starts),
        RunGraphs.subprocess("sp", alternatives(starts)), List.of(starts));
  }

  @Test
  void acceptsAStartOfEachKindInTheMainProcess() {
    Graph process = alternatives(plain("s"), byMessage("sm", "pedido"),
        bySignal("ss", "parada"), byCycle("st", "R/P1D"));

    assertEquals(List.of(), errorsOf(process));
  }

  @Test
  void acceptsManyLinksOutOfTheSameStart() {
    assertEquals(List.of(), errorsOf(fanning(plain("s"), "a", "b", "c")));
  }

  @Test
  void aSingleStartIsNotOneOfMany() {
    List<ValidationIssue> issues = validator
        .validate(alternatives(byMessage("sm", "pedido")));

    assertFalse(keys(issues).contains("multiple-starts:sm"));
  }

  @Test
  void aSubprocessTakesOnlyOneStart() {
    List<ValidationIssue> issues = ofSubprocess(plain("a"), plain("b"));

    assertEquals(List.of("multiple-starts:a", "multiple-starts:b"),
        keys(issues));
    assertEquals("a: o subprocesso deve ter um só Início.",
        issues.getFirst().message());
    assertTrue(issues.getFirst().isError());
  }

  @Test
  void theStartOfASubprocessDoesNotWaitForAnEvent() {
    ValidationIssue issue = issue(ofSubprocess(byMessage("sm", "pedido")),
        "start-event-in-subprocess:sm");

    assertEquals("sm: o Início de um subprocesso não espera um evento; ele "
        + "começa quando o fluxo chega ao bloco.", issue.message());
    assertEquals("eventDefinitions", issue.field());
  }

  @Test
  void theCopyOfACalledVersionKeepsItsEventStarts() {
    List<Node> starts = List.of(plain("a"), byMessage("sm", "pedido"));

    assertEquals(List.of(),
        StartRules.of(alternatives(plain("a")), calling(), starts));
  }

  @Test
  void aCallNeedsOnePlainStartInTheCalledVersion() {
    Graph caller = around(calling());

    for (Graph version : List.of(alternatives(byMessage("sm", "pedido")),
        alternatives(plain("a"), plain("b")))) {
      List<ValidationIssue> issues = CallRules.of(caller,
          PublishedGraphs.of(Map.of(CALLED.ref(), version)));

      assertEquals(List.of("call-start:sp"), keys(issues));
      assertEquals("sp: o processo chamado precisa ter um Início sem gatilho, "
          + "e um só, para a chamada começar por ele.",
          issues.getFirst().message());
    }
  }

  @Test
  void theEventStartOfTheCopyDoesNotAskForItsMessageInTheCaller() {
    Graph drawn = alternatives(plain("a"), byMessage("sm", "pedido"));
    Graph copy = Graph.of(drawn.nodes(), drawn.edges());

    assertEquals(List.of(), validator
        .validateLevel(copy, calling(), PublishedGraphs.none()).stream()
        .filter(ValidationIssue::isError).toList());
    assertTrue(
        issue(validator.validate(copy), "unknown-message:sm:def-sm")
            .isError());
  }

  @Test
  void aCallIgnoresTheEventStartsOfTheCalledVersion() {
    Graph caller = around(calling());
    Graph version = alternatives(plain("a"), byMessage("sm", "pedido"));

    assertEquals(List.of(), CallRules.of(caller,
        PublishedGraphs.of(Map.of(CALLED.ref(), version))));
  }

  @Test
  void theMessageThatStartsTheProcessIsDeclared() {
    assertTrue(issueOf(byMessage("sm", null),
        "missing-message-reference:sm:def-sm").isError());
  }

  @Test
  void theSignalThatStartsTheProcessIsDeclared() {
    ValidationIssue issue = issueOf(bySignal("ss", null),
        "missing-signal-reference:ss:def-ss");

    assertEquals("ss: escolha o sinal que inicia o processo.",
        issue.message());
  }

  @Test
  void aStartWaitsForOnlyOneEvent() {
    Node start = plain("s").with(NodeField.EVENT_DEFINITIONS,
        List.of(EventDefinition.MessageDefinition.of("m", "pedido"),
            EventDefinition.SignalDefinition.of("g", "parada")));

    assertEquals("s: o Início espera um só evento; use outro Início para o "
        + "segundo.", issueOf(start, "start-with-many-events:s").message());
  }

  @Test
  void theOldTriggerDoesNotStayBesideTheEvent() {
    Node start = byMessage("sm", "pedido").with(NodeField.TRIGGER, "schedule");

    List<ValidationIssue> issues = validator.validate(alternatives(start));

    assertTrue(issue(issues, "conflicting-start-trigger:sm").isError());
    assertFalse(keys(issues).contains("missing-schedule:sm"));
  }

  @Test
  void theManualTriggerOfTheOldFormatDoesNotConflict() {
    Node start = byMessage("sm", "pedido").with(NodeField.TRIGGER, "manual");

    assertEquals(List.of(), errorsOf(alternatives(start)));
  }

  @Test
  void theTimeOfTheStartIsOnlyOne() {
    Node start = timed(new TimerDefinition("d", "2026-12-25T10:00", "PT1H",
        null, List.of(), Map.of()));

    assertTrue(issueOf(start, "timer-with-many-times:s:d").isError());
  }

  @Test
  void theTimeOfTheStartIsNotADuration() {
    ValidationIssue issue = issueOf(timed(TimerDefinition.after("d", "PT1H")),
        "timer-duration-not-allowed:s:d");

    assertTrue(issue.isError());
    assertEquals("s: o tempo do Início não pode ser uma duração; escreva a "
        + "data, como 2026-12-25T10:00, ou a repetição, como R/P1D.",
        issue.message());
  }

  @Test
  void theDurationOfTheStartIsRefusedOnceEvenWhenItIsAnExpression() {
    List<ValidationIssue> errors = errorsOf(
        alternatives(timed(TimerDefinition.after("d", "etapas.t.prazo"))));

    assertEquals(List.of("timer-duration-not-allowed:s:d"), keys(errors));
  }

  static Stream<TimerDefinition> timesThatResultInADuration() {
    return Stream.of(TimerDefinition.at("d", "PT1H"),
        TimerDefinition.at("d", "prazo"),
        TimerDefinition.every("d", "prazo"));
  }

  @ParameterizedTest
  @MethodSource("timesThatResultInADuration")
  void theDurationIsNotAcceptedInThePlaceOfTheOtherTimes(
      TimerDefinition timer) {
    GraphValidator calculating = new GraphValidator(
        new ScriptedExpressions().returning("prazo", "PT1H"));

    assertTrue(issue(calculating.validate(alternatives(timed(timer))),
        "timer-duration-not-allowed:s:d").isError());
  }

  @Test
  void theOtherWaitsStillAcceptADuration() {
    assertEquals(List.of(), errorsOf(FlowEventGraphs
        .chain(FlowEventGraphs.lasting("w", NodeKind.TIMER, "PT1H"))));
  }

  @Test
  void theStartWithoutATimeAsksOnlyForTheOnesItAccepts() {
    assertEquals(
        "s: indique a data ou a repetição do Início por tempo.",
        issueOf(timed(TimerDefinition.at("d", null)),
            "timer-without-time:s:d").message());
  }

  @Test
  void theTimeOfTheStartIsInIsoFormat() {
    assertTrue(issueOf(timed(TimerDefinition.at("d", "2026-12-25")),
        "timer-not-iso:s:d").isError());
    assertTrue(issueOf(timed(TimerDefinition.every("d", "R/PT5S")),
        "timer-cycle-too-short:s:d").isError());
  }

  @Test
  void theTimeOfTheStartReadsNoData() {
    ValidationIssue issue = issueOf(
        timed(TimerDefinition.at("d", "etapas.t.data")),
        "timer-expression:s:d");

    assertTrue(issue.isError());
    assertEquals("s: a data não está em ISO 8601 e é lida como expressão: o "
        + "Início é calculado antes de o processo começar e não lê "
        + "\"etapas.t.data\".", issue.message());
  }

  @Test
  void theZoneOfTheStartIsInTheIanaBase() {
    TimerDefinition daily = TimerDefinition.every("d", "R/P1D");

    assertEquals(List.of(),
        errorsOf(alternatives(timed(daily.in("America/Sao_Paulo")))));
    assertEquals("s: o fuso horário não existe; use um nome da base IANA, "
        + "como America/Sao_Paulo.",
        issueOf(timed(daily.in("Marte/Olympus")), "timer-unknown-zone:s:d")
            .message());
  }

  @Test
  void onlyTheStartAcceptsAZone() {
    Node wait = FlowEventGraphs.lasting("w", NodeKind.TIMER, "PT1H").with(
        NodeField.EVENT_DEFINITIONS,
        List.of(TimerDefinition.after("d", "PT1H").in("America/Sao_Paulo")));

    assertTrue(issue(validator.validate(FlowEventGraphs.chain(wait)),
        "timer-zone-not-allowed:w:d").isError());
  }
}
