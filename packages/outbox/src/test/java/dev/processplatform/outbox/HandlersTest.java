package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;

class HandlersTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final MockedClients clients = new MockedClients();
  private final OutboxPublisher publisher = clients.publisher();
  private final PublisherHandler publisherHandler = new PublisherHandler(JSON,
      publisher);
  private final SweepHandler sweepHandler = new SweepHandler(JSON,
      new OutboxSweep(clients.dynamo, publisher, Samples.SETTINGS,
          Samples.CLOCK));

  @Test
  void publishesThePendingEventsInsertedInTheOutbox() throws IOException {
    clients.busAccepts();
    clients.tableAcceptsUpdates();
    ArrayNode records = JSON.createArrayNode();
    records
        .add(streamRecordOf("1", "INSERT", Samples.pending(Samples.start())));
    records
        .add(streamRecordOf("2", "MODIFY", Samples.pending(Samples.start())));
    records.add(streamRecordOf("3", "INSERT", Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#c-1"), "sk",
        AttributeValue.fromS("CARD"))));
    records.add(
        streamRecordOf("4", "INSERT", OutboxItem.of("w-1", Samples.cancel(),
            Samples.NOW, Samples.NOW, Messages.withSchemas(),
            Samples.CHANGE)));

    JsonNode response = handle(records);

    assertEquals(0, response.path("batchItemFailures").size());
    verify(clients.events).putEvents(any(PutEventsRequest.class));
  }

  @Test
  void countsTheRejectedEventsAsHandled() throws IOException {
    clients.tableAcceptsUpdates();
    ArrayNode records = JSON.createArrayNode();
    records.add(
        streamRecordOf("1", "INSERT",
            Samples.pending(Samples.start("{\"x\":1}"))));

    JsonNode response = handle(records);

    assertEquals(0, response.path("batchItemFailures").size());
    clients.nothingWasPublished();
  }

  @Test
  void stopsAtTheFirstRecordThatFails() throws IOException {
    clients.busFails();
    ArrayNode records = JSON.createArrayNode();
    records
        .add(streamRecordOf("7", "INSERT", Samples.pending(Samples.start())));
    records
        .add(streamRecordOf("8", "INSERT", Samples.pending(Samples.cancel())));

    JsonNode response = handle(records);

    assertEquals(1, response.path("batchItemFailures").size());
    assertEquals("7", response.path("batchItemFailures").get(0)
        .path("itemIdentifier").asText());
  }

  @Test
  void answersAnEmptyBatch() throws IOException {
    JsonNode response = handle(JSON.createArrayNode());

    assertEquals("{\"batchItemFailures\":[]}", response.toString());
    verify(clients.events, never()).putEvents(any(PutEventsRequest.class));
  }

  @Test
  void answersTheSummaryOfTheSweep() throws IOException {
    when(clients.dynamo.scan(any(ScanRequest.class))).thenReturn(
        CompletableFuture.completedFuture(ScanResponse.builder().build()));

    JsonNode response = sweep();

    assertEquals(0, response.path("found").asInt());
    assertEquals(0, response.path("published").asInt());
    assertEquals(0, response.path("rejected").asInt());
    assertEquals(false, response.path("stopped").asBoolean());
  }

  @Test
  void answersThatTheSweepStoppedWhenTheTableFails() throws IOException {
    when(clients.dynamo.scan(any(ScanRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("down")));

    assertEquals(true, sweep().path("stopped").asBoolean());
  }

  @Test
  void needsTheirDependencies() {
    assertThrows(NullPointerException.class,
        () -> new PublisherHandler(JSON, null));
    assertThrows(NullPointerException.class,
        () -> new SweepHandler(null, null));
  }

  @Test
  void producesThePublisherAndTheSweepFromTheClients() {
    OutboxProducers producers = new OutboxProducers();
    OutboxPublisher produced = producers.publisher(clients.dynamo,
        clients.events, Samples.SETTINGS, Samples.CLOCK);

    assertEquals(OutboxSweep.class, producers.sweep(clients.dynamo,
        produced, Samples.SETTINGS, Samples.CLOCK).getClass());
  }

  private JsonNode handle(ArrayNode records) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    event.set("Records", records);
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    publisherHandler.handleRequest(
        new ByteArrayInputStream(JSON.writeValueAsBytes(event)), output, null);
    return JSON.readTree(output.toByteArray());
  }

  private JsonNode sweep() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    sweepHandler.handleRequest(new ByteArrayInputStream(
        "{\"source\":\"aws.events\"}".getBytes()), output, null);
    return JSON.readTree(output.toByteArray());
  }

  private static ObjectNode streamRecordOf(String sequence, String eventName,
      Map<String, AttributeValue> item) {
    ObjectNode streamRecord = JSON.createObjectNode();
    streamRecord.put("eventName", eventName);
    ObjectNode change = streamRecord.putObject("dynamodb");
    change.put("SequenceNumber", sequence);
    ObjectNode image = change.putObject("NewImage");
    for (Map.Entry<String, AttributeValue> attribute : item.entrySet()) {
      AttributeValue value = attribute.getValue();
      if (value.s() != null) {
        image.putObject(attribute.getKey()).put("S", value.s());
      } else {
        image.putObject(attribute.getKey()).put("N", value.n());
      }
    }
    return streamRecord;
  }
}
