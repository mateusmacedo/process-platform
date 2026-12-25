package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

/** O span de cada registro dos lotes do stream (ADR 0055). */
class TracedBatchesTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private InMemoryTraces traces;

  @BeforeEach
  void startRecording() {
    traces = new InMemoryTraces();
  }

  @AfterEach
  void stop() {
    traces.close();
  }

  private static final class SecondFails implements StreamChanges {

    @Override
    public Uni<Void> apply(StreamRecord change) {
      if ("2".equals(change.sequenceNumber())) {
        return Uni.createFrom().failure(new IllegalStateException("down"));
      }
      return Uni.createFrom().voidItem();
    }

    @Override
    public Optional<String> tracedType(StreamRecord change) {
      return change.text("type");
    }
  }

  @Test
  void marksOnlyTheRecordThatFailed() throws IOException {
    handle(new SecondFails());

    List<SpanData> spans = traces.spans();
    assertEquals(2, spans.size());
    assertEquals("process card.moved.v1", spans.get(0).getName());
    assertEquals(StatusCode.UNSET, spans.get(0).getStatus().getStatusCode());
    assertEquals(InMemoryTraces.TRACE_ID,
        spans.get(0).getLinks().get(0).getSpanContext().getTraceId());
    assertEquals(StatusCode.ERROR, spans.get(1).getStatus().getStatusCode());
  }

  @Test
  void opensNoSpanForAConsumerThatDoesNotTraceTheRecord() throws IOException {
    handle(change -> Uni.createFrom().voidItem());

    assertEquals(List.of(), traces.spans());
  }

  @Test
  void tracesEachPublicationAndMarksTheFailedOne() throws IOException {
    MockedClients clients = new MockedClients();
    clients.busFails();
    Map<String, AttributeValue> item = Samples.pending(Samples.start());

    publish(clients.publisher(), item);

    SpanData span = traces.spans().get(0);
    assertEquals("publish run.start-requested.v1", span.getName());
    assertEquals(StatusCode.ERROR, span.getStatus().getStatusCode());
  }

  @Test
  void namesThePublicationOfACommandTheServiceDeclares() throws IOException {
    MockedClients clients = new MockedClients();
    clients.busFails();
    OutboxSettings declared = new OutboxSettings(Samples.SETTINGS.tableName(),
        Samples.SETTINGS.busArn(), Messages
            .withSchemasAndCommands(Set.of("run.cancel-requested.v1")));

    publish(new OutboxPublisher(clients.dynamo, clients.events, declared,
        Samples.CLOCK), Samples.pending(Samples.cancel()));

    assertEquals("publish run.cancel-requested.v1",
        traces.spans().get(0).getName());
  }

  @Test
  void marksTheRejectedEvent() throws IOException {
    MockedClients clients = new MockedClients();
    clients.tableAcceptsUpdates();

    publish(clients.publisher(),
        Samples.pending(Samples.start("{\"x\":1}")));

    assertEquals(StatusCode.ERROR,
        traces.spans().get(0).getStatus().getStatusCode());
  }

  @Test
  void tracesEachRunOfTheSweepAndMarksTheOneThatStopped()
      throws IOException {
    MockedClients clients = new MockedClients();
    when(clients.dynamo.scan(any(ScanRequest.class))).thenReturn(
        CompletableFuture.completedFuture(ScanResponse.builder().build()),
        CompletableFuture.failedFuture(new IllegalStateException("down")));
    SweepHandler handler = new SweepHandler(JSON,
        new OutboxSweep(clients.dynamo, clients.publisher(), Samples.SETTINGS,
            Samples.CLOCK));

    sweep(handler);
    sweep(handler);

    List<SpanData> spans = traces.spans();
    assertEquals(List.of("process sweep", "process sweep"),
        spans.stream().map(SpanData::getName).toList());
    assertEquals(List.of(StatusCode.UNSET, StatusCode.ERROR),
        spans.stream().map(span -> span.getStatus().getStatusCode()).toList());
    SpanData first = spans.getFirst();
    assertEquals(SpanKind.CONSUMER, first.getKind());
    assertFalse(first.getParentSpanContext().isValid());
    assertEquals(List.of(), first.getLinks());
  }

  private static void sweep(SweepHandler handler) throws IOException {
    handler.handleRequest(new ByteArrayInputStream("{}".getBytes()),
        new ByteArrayOutputStream(), null);
  }

  private void publish(OutboxPublisher publisher,
      Map<String, AttributeValue> item) throws IOException {
    ArrayNode records = JSON.createArrayNode();
    records.add(HandlersTest.streamRecordOf("1", "INSERT", item));
    ObjectNode event = JSON.createObjectNode();
    event.set("Records", records);
    new PublisherHandler(JSON, publisher).handleRequest(
        new ByteArrayInputStream(JSON.writeValueAsBytes(event)),
        new ByteArrayOutputStream(), null);
  }

  private void handle(StreamChanges changes) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    ArrayNode records = event.putArray("Records");
    for (String sequence : List.of("1", "2", "3")) {
      ObjectNode change = records.addObject().put("eventName", "INSERT")
          .putObject("dynamodb").put("SequenceNumber", sequence);
      ObjectNode image = change.putObject("NewImage");
      image.putObject("type").put("S", "card.moved.v1");
      image.putObject(TraceParent.FIELD).put("S", InMemoryTraces.ORIGIN);
    }
    new StreamBatch(JSON, changes).handle(
        new ByteArrayInputStream(JSON.writeValueAsBytes(event)),
        new ByteArrayOutputStream());
  }
}
