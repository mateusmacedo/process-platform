package dev.processplatform.integration.consumer;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.processplatform.integration.core.application.service.ShutDownWorkspace;
import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.application.service.InMemoryWebhooks;
import dev.processplatform.integration.core.application.service.InMemoryMachineClients;
import dev.processplatform.integration.core.application.service.InMemoryInboundIntegrations;
import dev.processplatform.integration.consumer.adapters.in.queue.DeliveriesHandler;
import dev.processplatform.integration.consumer.adapters.in.queue.InboxHandler;
import dev.processplatform.integration.consumer.adapters.out.queue.DeliveryMessages;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import dev.processplatform.integration.core.application.service.AttemptDelivery;
import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.TraceParent;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import jakarta.inject.Inject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Os spans da fila de entrada e das entregas do {@code integration}. */
@QuarkusTest
@TestProfile(MessageTracingTest.TracedProfile.class)
class MessageTracingTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String ORIGIN = "00-" + TRACE_ID
      + "-00f067aa0ba902b7-01";

  @Inject
  RecordedSpans recorded;

  @Inject
  Vertx vertx;

  @Inject
  WebhookSender sender;

  @Test
  void sendsTheWebhooksThroughTheVertxOfTheApplication() {
    assertNotNull(vertx);
    assertNotNull(sender);
  }

  @Test
  void marksOnlyTheInboxMessageThatFailed() throws IOException {
    FanOutEvent fanOut = mock(FanOutEvent.class);
    when(fanOut.execute(any())).thenReturn(Uni.createFrom().item(1),
        Uni.createFrom().failure(new IllegalStateException("down")));
    InboxHandler handler = new InboxHandler(JSON, fanOut,
        new ShutDownWorkspace(new InMemoryWorkspaceClosures(),
            new InMemoryInboundIntegrations(), new InMemoryMachineClients(),
            new InMemoryWebhooks(), Clock.systemUTC()));
    int before = recorded.all().size();

    JsonNode response = batch(handler::handleRequest,
        event(ORIGIN), event("lixo"), "não é JSON");

    assertEquals(List.of("m-2", "m-3"), response.path("batchItemFailures")
        .findValuesAsText("itemIdentifier"));
    List<SpanData> spans = since(before);
    assertEquals(List.of("process card.created.v1",
        "process card.created.v1", "process unknown"),
        spans.stream().map(SpanData::getName).toList());
    assertEquals(List.of(StatusCode.UNSET, StatusCode.ERROR,
        StatusCode.ERROR),
        spans.stream().map(span -> span.getStatus().getStatusCode()).toList());
    assertEquals(List.of(1, 0, 0),
        spans.stream().map(span -> span.getLinks().size()).toList());
  }

  @Test
  void carriesTheContextOfTheSenderInTheDeliveryQueue() throws IOException {
    DeliveryAttempt attempt = new DeliveryAttempt(new WorkspaceId("w-1"),
        new WebhookId("sub-1"), new DeliveryId("1765972800000-dlv1"), 0,
        Instant.parse("2026-12-17T12:00:00Z"));
    String untraced = DeliveryMessages.encode(attempt);
    String traced;
    String parent;
    try (MessageSpan span = MessageSpan.process("card.created.v1",
        Optional.empty())) {
      traced = DeliveryMessages.encode(attempt);
      parent = TraceParent.current().orElseThrow();
    }
    AttemptDelivery deliver = mock(AttemptDelivery.class);
    when(deliver.execute(any())).thenReturn(Uni.createFrom().nullItem(),
        Uni.createFrom().failure(new IllegalStateException("envio")));
    int before = recorded.all().size();

    JsonNode response = batch(
        new DeliveriesHandler(JSON, deliver)::handleRequest, traced, untraced);

    assertFalse(untraced.contains(TraceParent.FIELD));
    assertEquals(Optional.of(parent),
        DeliveryMessages.traceparentOf(traced));
    assertEquals(Optional.empty(),
        DeliveryMessages.traceparentOf("não é JSON"));
    assertEquals(List.of("m-2"), response.path("batchItemFailures")
        .findValuesAsText("itemIdentifier"));
    List<SpanData> spans = since(before);
    assertEquals("process webhook delivery", spans.get(0).getName());
    assertTrue(parent.contains(
        spans.get(0).getLinks().get(0).getSpanContext().getSpanId()));
    assertTrue(spans.get(1).getLinks().isEmpty());
    assertEquals(StatusCode.ERROR, spans.get(1).getStatus().getStatusCode());
  }

  private List<SpanData> since(int before) {
    return recorded.all().subList(before, recorded.all().size());
  }

  private static String event(String traceparent) {
    ObjectNode event = JSON.createObjectNode().put("detail-type",
        "card.created.v1");
    ObjectNode detail = event.putObject("detail").put("eventId", "evt-1")
        .put("workspaceId", "w-1").put("occurredAt", "2026-12-17T11:59:00Z")
        .put("traceparent", traceparent);
    detail.putObject("body").put("boardId", "b-1");
    return event.toString();
  }

  @FunctionalInterface
  private interface Batch {

    void handle(ByteArrayInputStream input, ByteArrayOutputStream output,
        com.amazonaws.services.lambda.runtime.Context context)
        throws IOException;
  }

  private static JsonNode batch(Batch handler, String... bodies)
      throws IOException {
    ObjectNode batch = JSON.createObjectNode();
    ArrayNode records = batch.putArray("Records");
    for (int index = 0; index < bodies.length; index++) {
      records.addObject().put("messageId", "m-" + (index + 1)).put("body",
          bodies[index]);
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handle(new ByteArrayInputStream(
        batch.toString().getBytes(StandardCharsets.UTF_8)), output, null);
    return JSON.readTree(output.toByteArray());
  }

  public static final class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", "http://localhost:1",
          "quarkus.otel.bsp.schedule.delay", "100ms");
    }
  }
}
