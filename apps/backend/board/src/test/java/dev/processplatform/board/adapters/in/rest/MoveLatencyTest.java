package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import org.jboss.resteasy.reactive.server.SimpleResourceInfo;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import jakarta.ws.rs.container.ContainerResponseContext;

class MoveLatencyTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final List<String> lines = new ArrayList<>();
  private final IncomingRequest incoming = new IncomingRequest();
  private final MoveLatency latency = new MoveLatency(incoming,
      new MetricLines("board", Clock.systemUTC(), lines::add));

  private static SimpleResourceInfo resource(Class<?> type, String method) {
    SimpleResourceInfo resource = mock(SimpleResourceInfo.class);
    when(resource.getResourceClass()).thenAnswer(call -> type);
    when(resource.getMethodName()).thenReturn(method);
    return resource;
  }

  private static ContainerResponseContext status(int code) {
    ContainerResponseContext response = mock(ContainerResponseContext.class);
    when(response.getStatus()).thenReturn(code);
    return response;
  }

  @Test
  void measuresTheMoveOfACardAsAnEmfLineInMilliseconds() throws Exception {
    incoming.start("POST", "/v1/workspaces/w-1/cards/c-1/moves", "req-1");

    latency.measure(resource(CardsResource.class, "move"), status(200));

    assertEquals(1, lines.size());
    JsonNode line = JSON.readTree(lines.get(0));
    JsonNode metric = line.path("_aws").path("CloudWatchMetrics").get(0);
    assertEquals("ProcessPlatform", metric.path("Namespace").asText());
    assertEquals("CardMoveLatency",
        metric.path("Metrics").get(0).path("Name").asText());
    assertEquals("Milliseconds",
        metric.path("Metrics").get(0).path("Unit").asText());
    assertEquals("board", line.path("Service").asText());
    assertEquals("200", line.path("status").asText());
    assertTrue(line.path("CardMoveLatency").asLong() >= 0);
  }

  @Test
  void leavesTheOtherRoutesUnmeasured() {
    latency.measure(resource(CardsResource.class, "edit"), status(200));
    latency.measure(resource(MoveLatencyTest.class, "move"), status(200));
    latency.measure(null, status(404));

    assertEquals(List.of(), lines);
  }
}
