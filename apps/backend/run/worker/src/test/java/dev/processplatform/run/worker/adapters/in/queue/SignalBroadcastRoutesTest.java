package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import io.smallrye.mutiny.Uni;

/** As duas mensagens de sinal que o worker difunde. */
class SignalBroadcastRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final String THROWN = "run.signal-thrown.v1";
  private static final String PUBLISHED = "run.signal-publication-requested.v1";

  private final List<RunId> delivered = new ArrayList<>();
  private final List<SignalBroadcast> broadcasts = new ArrayList<>();
  private final BroadcastSignal useCase = new BroadcastSignal(
      (workspace, signal) -> Uni.createFrom()
          .item(List.of(new RunId("r-1"), new RunId("r-2"))),
      (run, broadcast) -> Uni.createFrom().item(() -> {
        delivered.add(run);
        broadcasts.add(broadcast);
        return null;
      }));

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

  @Test
  void theThrownSignalReachesTheOtherRuns() {
    SignalThrownRoute route = new SignalThrownRoute(useCase);
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("step", "x").put("stepName", "Avisar")
        .put("signalName", "parada");
    body.putObject("values");

    route.deliver(message(THROWN, "run", body)).await().atMost(WAIT);

    assertEquals(THROWN, route.type());
    assertEquals(List.of(new RunId("r-2")), delivered);
    assertEquals(new SignalBroadcast("evt-9", "parada", Map.of()),
        broadcasts.get(0));
  }

  @Test
  void thePublishedSignalReachesEveryRunUnderTheSenderKey() {
    SignalPublicationRequestedRoute route = new SignalPublicationRequestedRoute(
        useCase);

    route.deliver(message(PUBLISHED, "integration", published("ws-1")))
        .await().atMost(WAIT);

    assertEquals(PUBLISHED, route.type());
    assertEquals(List.of(new RunId("r-1"), new RunId("r-2")), delivered);
    assertEquals(new SignalBroadcast("int-01:conta-7731", "parada",
        Map.of("motivo", "chuva")), broadcasts.get(0));
  }

  @Test
  void refusesAPublicationForAnotherWorkspace() {
    SignalPublicationRequestedRoute route = new SignalPublicationRequestedRoute(
        useCase);
    InboxMessage foreign = message(PUBLISHED, "integration",
        published("ws-2"));

    assertThrows(MalformedMessage.class,
        () -> route.deliver(foreign).await().atMost(WAIT));
    assertEquals(List.of(), delivered);
  }
}
