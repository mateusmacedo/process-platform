package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;

class DynamoRunsMetricTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final CommandContext CLOSE = RunSamples
      .context(Actor.system(), "evt-close");

  private static final String SECRET = "valor-da-carga";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final List<String> lines = new ArrayList<>();
  private final DynamoRuns runs = new DynamoRuns(dynamo.client,
      MockedDynamo.CONFIG, dynamo.records(),
      new MetricLines("run-worker", MockedDynamo.CLOCK, lines::add));

  @Test
  void countsTheRevisionsOfTheRunWhenItCloses() throws Exception {
    dynamo.acceptsWrites();
    RunFact closed = new RunClosed(
        RunSamples.occurrence("system", "evt-close"), "c-1", "b-1",
        "completed", Optional.empty(), Optional.empty());

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), closed),
        CLOSE));

    assertEquals(1, lines.size());
    JsonNode line = JSON.readTree(lines.get(0));
    JsonNode metric = line.path("_aws").path("CloudWatchMetrics").get(0);
    assertEquals("RunTransitions",
        metric.path("Metrics").get(0).path("Name").asText());
    assertEquals("Count", metric.path("Metrics").get(0).path("Unit").asText());
    assertEquals("run", line.path("Service").asText());
    assertEquals(RunSamples.STORED.value(),
        line.path("RunTransitions").asLong());
    assertEquals("completed", line.path("cause").asText());
  }

  static Stream<Arguments> eventFacts() {
    Occurrence at = RunSamples.occurrence("system", "evt-close");
    Optional<String> code = Optional.of("E-1");
    return Stream.of(
        Arguments.of("ErrorThrown",
            new RunFact.ErrorThrown(at, "pay", "Pagar", code, "Recusado",
                "activity"),
            Map.of("errorCode", "E-1", "origin", "activity")),
        Arguments.of("ErrorCaught",
            new RunFact.ErrorCaught(at, "pay", "Pagar", "catch", "Tratar",
                code),
            Map.of("errorCode", "E-1")),
        Arguments.of("ErrorPropagated",
            new RunFact.ErrorPropagated(at, code, "Recusado"),
            Map.of("errorCode", "E-1")),
        Arguments.of("ErrorUnhandled", incident(at, "unhandled-error", code),
            Map.of("errorCode", "E-1")),
        Arguments.of("EscalationThrown",
            new RunFact.EscalationThrown(at, "pay", "Pagar", code, "Atraso",
                "event"),
            Map.of("escalationCode", "E-1", "origin", "event")),
        Arguments.of("EscalationCaught",
            new RunFact.EscalationCaught(at, "pay", "Pagar", "catch",
                "Tratar", code, false),
            Map.of("escalationCode", "E-1", "interrupting", "false")),
        Arguments.of("EscalationUnresolved",
            new RunFact.EscalationUnresolved(at, "pay", "Pagar", code,
                "Atraso", "child"),
            Map.of("escalationCode", "E-1", "origin", "child")),
        Arguments.of("EscalationPropagated",
            new RunFact.EscalationPropagated(at, code, "Atraso"),
            Map.of("escalationCode", "E-1")),
        Arguments.of("SignalThrown",
            new RunFact.SignalThrown(at, "pay", "Pagar", "parada",
                Map.of("motivo", SECRET)),
            Map.of("signalName", "parada")),
        Arguments.of("SignalCaught",
            new RunFact.SignalCaught(at, "pay", "Pagar", "catch", "Tratar",
                "parada", true),
            Map.of("signalName", "parada", "interrupting", "true")),
        Arguments.of("MessageSent",
            new RunFact.MessageSent(at, "pay", "Pagar", "pagamento",
                Map.of("motivo", SECRET)),
            Map.of("messageName", "pagamento")),
        Arguments.of("MessageCaught",
            new RunFact.MessageCaught(at, "pay", "Pagar", "catch", "Tratar",
                "pagamento", false),
            Map.of("messageName", "pagamento", "interrupting", "false")));
  }

  private static RunFact incident(Occurrence at, String cause,
      Optional<String> code) {
    return new RunFact.IncidentOpened(at, "incident-1", "token-1", "pay",
        "Pagar", cause, Optional.empty(),
        Optional.of(new Incident.Detail(code, "Não foi capturado.")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("eventFacts")
  void countsEachFactOfTheProcessEvents(String metric, RunFact fact,
      Map<String, String> properties) throws Exception {
    dynamo.acceptsWrites();

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), fact),
        CLOSE));

    assertEquals(1, lines.size());
    JsonNode line = JSON.readTree(lines.get(0));
    assertEquals(metric, nameIn(line));
    assertEquals(1, line.path(metric).asLong());
    properties.forEach((name, value) -> assertEquals(value,
        line.path(name).asText()));
    assertFalse(lines.get(0).contains(SECRET));
  }

  @Test
  void leavesOutTheCodeOfTheErrorThatHasNone() throws Exception {
    dynamo.acceptsWrites();
    RunFact thrown = new RunFact.ErrorThrown(
        RunSamples.occurrence("system", "evt-close"), "pay", "Pagar",
        Optional.empty(), "Recusado", "event");

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), thrown),
        CLOSE));

    assertFalse(JSON.readTree(lines.get(0)).has("errorCode"));
  }

  @Test
  void countsAsUnhandledOnlyTheIncidentOfAnError() {
    dynamo.acceptsWrites();
    RunFact other = incident(RunSamples.occurrence("system", "evt-close"),
        "activity-failed", Optional.of("timeout"));

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), other),
        CLOSE));

    assertEquals(List.of(), lines);
  }

  private static String nameIn(JsonNode line) {
    return line.path("_aws").path("CloudWatchMetrics").get(0).path("Metrics")
        .get(0).path("Name").asText();
  }

  @Test
  void leavesTheRunThatStaysOpenUncounted() {
    dynamo.acceptsWrites();

    await(runs.save(WORKSPACE, Change.none(RunSamples.activeRun()), CLOSE));

    assertEquals(List.of(), lines);
  }
}
