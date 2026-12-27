package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.application.service.StartRig;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import io.smallrye.mutiny.Uni;

/** As duas mensagens de sinal que o worker difunde. */
class SignalBroadcastRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final String THROWN = "run.signal-thrown.v1";
  private static final String PUBLISHED = "run.signal-publication-requested.v1";

  private final List<RunId> delivered = new ArrayList<>();
  private final List<SignalBroadcast> broadcasts = new ArrayList<>();
  private final Set<RunId> closed = new HashSet<>();
  private final List<RunId> hearing = new ArrayList<>(
      List.of(new RunId("r-1"), new RunId("r-2")));
  private final List<String> measures = new ArrayList<>();
  private final MetricLines metrics = new MetricLines("run-worker",
      Clock.systemUTC(), measures::add);
  private final StartRig rig = new StartRig(new ScriptedExpressions());
  private final BroadcastSignal useCase = new BroadcastSignal(
      (workspace, signal) -> Uni.createFrom().item(List.copyOf(hearing)),
      (run, broadcast) -> Uni.createFrom().item(() -> {
        delivered.add(run);
        broadcasts.add(broadcast);
        return !closed.contains(run);
      }), rig.events());

  private JsonNode onlyMeasure() throws JsonProcessingException {
    assertEquals(1, measures.size());
    return JSON.readTree(measures.get(0));
  }

  private static InboxMessage message(String type, String origin,
      ObjectNode body) {
    ObjectNode content = InboxSamples.envelope(type, "evt-9", origin)
        .put("workspaceId", "ws-1").put("origin", origin)
        .put("aggregateVersion", 1);
    content.set("body", body);
    return InboxMessage.parse(JSON, InboxSamples.event(type, content));
  }

  private static ObjectNode published(String workspace) {
    ObjectNode body = JSON.createObjectNode().put("workspaceId", workspace)
        .put("integrationId", "int-01").put("integrationName", "Gateway")
        .put("senderKey", "conta-7731").put("signalName", "parada");
    body.putObject("values").put("motivo", "chuva");
    return body;
  }

  private static ObjectNode thrown() {
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("step", "x").put("stepName", "Avisar")
        .put("signalName", "parada");
    body.putObject("values");
    return body;
  }

  @Test
  void theThrownSignalReachesTheOtherRuns() {
    SignalThrownRoute route = new SignalThrownRoute(useCase, metrics);
    ObjectNode body = thrown();

    route.deliver(message(THROWN, "run", body)).await().atMost(WAIT);

    assertEquals(THROWN, route.type());
    assertEquals(List.of(new RunId("r-2")), delivered);
    assertEquals(new SignalBroadcast("evt-9", "parada", Map.of()),
        broadcasts.get(0));
  }

  @Test
  void thePublishedSignalReachesEveryRunUnderTheSenderKey() {
    SignalPublicationRequestedRoute route = new SignalPublicationRequestedRoute(
        useCase, metrics);

    route.deliver(message(PUBLISHED, "integration", published("ws-1")))
        .await().atMost(WAIT);

    assertEquals(PUBLISHED, route.type());
    assertEquals(List.of(new RunId("r-1"), new RunId("r-2")), delivered);
    assertEquals(new SignalBroadcast("int-01:conta-7731", "parada",
        Map.of("motivo", "chuva")), broadcasts.get(0));
  }

  @Test
  void bothRoutesCarryTheObjectAndTheListOfTheLoad() {
    ObjectNode thrown = thrown();
    ObjectNode published = published("ws-1");
    for (ObjectNode body : List.of(thrown, published)) {
      ObjectNode values = body.putObject("values");
      values.putObject("cliente").put("nome", "Ana");
      values.putArray("itens").addObject().put("quantidade", 3);
    }

    new SignalThrownRoute(useCase, metrics)
        .deliver(message(THROWN, "run", thrown)).await().atMost(WAIT);
    new SignalPublicationRequestedRoute(useCase, metrics)
        .deliver(message(PUBLISHED, "integration", published)).await()
        .atMost(WAIT);

    Map<String, Object> loaded = Map.of("cliente", Map.of("nome", "Ana"),
        "itens", List.of(Map.of("quantidade", 3.0)));
    assertEquals(Set.of(loaded), broadcasts.stream()
        .map(SignalBroadcast::values).collect(Collectors.toSet()));
  }

  @Test
  void theLineTellsWhoReceivedFromWhoHadAlreadyClosed() throws Exception {
    hearing.add(new RunId("r-3"));
    closed.add(new RunId("r-2"));
    InboxMessage message = message(THROWN, "run", thrown());

    try (CapturedLog log = CapturedLog.of(SignalThrownRoute.class)) {
      new SignalThrownRoute(useCase, metrics).deliver(message).await()
          .atMost(WAIT);

      log.assertCorrelated("Sinal difundido", "ws-1",
          message.context().correlationId());
      assertEquals(List.of("Sinal difundido: sinal=parada inscritas=2"
          + " entregues=1 inícios=0 encerradas=[r-2] lançou=r-1"
          + " eventId=evt-9"),
          log.messages());
    }
    assertEquals("run", onlyMeasure().path("origin").asText());
  }

  @Test
  void theSignalNobodyHearsIsLoggedAndMeasuredAsZero() throws Exception {
    hearing.clear();
    InboxMessage message = message(PUBLISHED, "integration",
        published("ws-1"));

    try (CapturedLog log = CapturedLog
        .of(SignalPublicationRequestedRoute.class)) {
      new SignalPublicationRequestedRoute(useCase, metrics).deliver(message)
          .await().atMost(WAIT);

      log.assertCorrelated("Sinal externo difundido", "ws-1",
          message.context().correlationId());
      assertEquals(List.of("Sinal externo difundido: sinal=parada inscritas=0"
          + " entregues=0 inícios=0 encerradas=[] integração=int-01"
          + " eventId=evt-9"),
          log.messages());
    }
    JsonNode measure = onlyMeasure();
    assertEquals(0, measure.path("SignalBroadcastReach").asInt(-1));
    assertEquals("integration", measure.path("origin").asText());
    assertEquals("0", measure.path("subscribed").asText());
  }

  /** NOTE: quem lança não escuta o próprio sinal por aqui. */
  @Test
  void theSignalOfTheProcessThatNoOtherRunHearsIsLoggedAndMeasuredAsZero()
      throws Exception {
    hearing.remove(new RunId("r-2"));
    InboxMessage message = message(THROWN, "run", thrown());

    try (CapturedLog log = CapturedLog.of(SignalThrownRoute.class)) {
      new SignalThrownRoute(useCase, metrics).deliver(message).await()
          .atMost(WAIT);

      assertEquals(List.of("Sinal difundido: sinal=parada inscritas=0"
          + " entregues=0 inícios=0 encerradas=[] lançou=r-1"
          + " eventId=evt-9"),
          log.messages());
    }
    JsonNode measure = onlyMeasure();
    assertEquals(List.of(), delivered);
    assertEquals(0, measure.path("SignalBroadcastReach").asInt(-1));
    assertEquals("run", measure.path("origin").asText());
    assertEquals("0", measure.path("subscribed").asText());
  }

  @Test
  void measuresTheReachWithoutTheValuesOfTheSignal() throws Exception {
    closed.add(new RunId("r-2"));

    new SignalPublicationRequestedRoute(useCase, metrics)
        .deliver(message(PUBLISHED, "integration", published("ws-1")))
        .await().atMost(WAIT);

    JsonNode measure = onlyMeasure();
    assertEquals(1, measure.path("SignalBroadcastReach").asInt());
    assertEquals("2", measure.path("subscribed").asText());
    assertEquals("ws-1", measure.path("workspaceId").asText());
    assertEquals("parada", measure.path("signalName").asText());
    assertFalse(measures.get(0).contains("chuva"));
  }

  @Test
  void refusesAPublicationForAnotherWorkspace() {
    SignalPublicationRequestedRoute route = new SignalPublicationRequestedRoute(
        useCase, metrics);
    InboxMessage foreign = message(PUBLISHED, "integration",
        published("ws-2"));

    assertThrows(MalformedMessage.class,
        () -> route.deliver(foreign).await().atMost(WAIT));
    assertEquals(List.of(), delivered);
  }
}
