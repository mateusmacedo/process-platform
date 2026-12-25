package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

class MetricLinesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final List<String> lines = new ArrayList<>();
  private final MetricLines metrics = new MetricLines("board-consumer", CLOCK,
      lines::add);

  private JsonNode onlyLine() throws IOException {
    assertEquals(1, lines.size());
    return JSON.readTree(lines.get(0));
  }

  @Test
  void writesADurationAsAnEmfLineOfTheServiceInMilliseconds()
      throws IOException {
    metrics.milliseconds("MessageAge", Duration.ofMillis(1250),
        Map.of("messageType", "run.closed.v1"));

    JsonNode line = onlyLine();
    JsonNode directive = line.path("_aws").path("CloudWatchMetrics").get(0);
    assertEquals(NOW.toEpochMilli(),
        line.path("_aws").path("Timestamp").asLong());
    assertEquals("ProcessPlatform", directive.path("Namespace").asText());
    assertEquals("Service", directive.path("Dimensions").get(0).get(0)
        .asText());
    assertEquals(1, directive.path("Dimensions").get(0).size());
    assertEquals("MessageAge", directive.path("Metrics").get(0).path("Name")
        .asText());
    assertEquals("Milliseconds", directive.path("Metrics").get(0)
        .path("Unit").asText());
    assertEquals("board", line.path("Service").asText());
    assertEquals("board-consumer", line.path("Application").asText());
    assertEquals(1250, line.path("MessageAge").asLong());
    assertEquals("run.closed.v1", line.path("messageType").asText());
  }

  @Test
  void separatesTheApplicationsOfAServiceInASecondSetOfDimensions()
      throws IOException {
    metrics.count("MessageAge", 1, Map.of("Application", "other"));

    JsonNode line = onlyLine();
    assertEquals(JSON.readTree("[[\"Service\"],[\"Service\",\"Application\"]]"),
        line.path("_aws").path("CloudWatchMetrics").get(0)
            .path("Dimensions"));
    assertEquals("board", line.path("Service").asText());
    assertEquals("board-consumer", line.path("Application").asText());
  }

  @Test
  void writesACountWithTheCountUnit() throws IOException {
    metrics.count("OutboxPending", 3, Map.of());

    JsonNode line = onlyLine();
    assertEquals("Count", line.path("_aws").path("CloudWatchMetrics").get(0)
        .path("Metrics").get(0).path("Unit").asText());
    assertEquals(3, line.path("OutboxPending").asLong());
  }

  @Test
  void neverWritesANegativeDuration() throws IOException {
    metrics.milliseconds("MessageAge", Duration.ofMillis(-40), Map.of());

    assertEquals(0, onlyLine().path("MessageAge").asLong());
  }

  @Test
  void keepsTheReservedFieldsWhenAPropertyUsesTheirNames()
      throws IOException {
    metrics.count("RunTransitions", 9, Map.of("Service", "other",
        "RunTransitions", "x", "_aws", "y"));

    JsonNode line = onlyLine();
    assertEquals("board", line.path("Service").asText());
    assertEquals(9, line.path("RunTransitions").asLong());
    assertFalse(line.path("_aws").isTextual());
  }

  @Test
  void takesTheServiceFromTheNameOfTheApplication() {
    assertEquals("run", MetricLines.serviceOf("run-worker"));
    assertEquals("task", MetricLines.serviceOf("task"));
    assertEquals("-x", MetricLines.serviceOf("-x"));
  }

  @Test
  void countsTheOverdueEventsTheSweepFound() throws IOException {
    MockedClients clients = new MockedClients();
    OutboxPublisher publisher = clients.publisher();
    when(clients.dynamo.scan(any(ScanRequest.class))).thenReturn(
        CompletableFuture.completedFuture(ScanResponse.builder().build()));
    SweepHandler handler = new SweepHandler(JSON, new OutboxSweep(
        clients.dynamo, publisher, Samples.SETTINGS, Samples.CLOCK), metrics);

    handler.handleRequest(new ByteArrayInputStream(
        "{\"source\":\"aws.events\"}".getBytes()), new ByteArrayOutputStream(),
        null);

    JsonNode line = onlyLine();
    assertEquals("OutboxPending", line.path("_aws").path("CloudWatchMetrics")
        .get(0).path("Metrics").get(0).path("Name").asText());
    assertEquals(0, line.path("OutboxPending").asLong());
  }

  @Test
  void writesThroughTheMetricsCategoryOutsideQuarkus() {
    assertDoesNotThrow(() -> MetricLines.ofThisApplication()
        .count("Probe", 1, Map.of()));
  }
}
