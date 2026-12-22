package dev.processplatform.integration.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.smallrye.mutiny.Uni;

class StreamHandlerTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  /** Guarda os registros recebidos e falha no de sequência {@code failing}. */
  private static final class RecordedChanges implements Changes {

    private final List<ChangeRecord> received = new ArrayList<>();
    private final String failing;

    RecordedChanges(String failing) {
      this.failing = failing;
    }

    @Override
    public Uni<Void> apply(ChangeRecord change) {
      received.add(change);
      if (change.sequenceNumber().equals(failing)) {
        return Uni.createFrom().failure(new IllegalStateException("falhou"));
      }
      return Uni.createFrom().voidItem();
    }
  }

  private static String streamRecord(String sequence, String eventName) {
    return """
        {"eventName":"%s","dynamodb":{"SequenceNumber":"%s",
        "NewImage":{"pk":{"S":"item-%s"},"total":{"N":"3"}}}}
        """.formatted(eventName, sequence, sequence);
  }

  private static JsonNode handle(Changes changes, String... records)
      throws IOException {
    String event = "{\"Records\":[" + String.join(",", records) + "]}";
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    new StreamHandler(JSON, changes).handleRequest(
        new ByteArrayInputStream(event.getBytes(StandardCharsets.UTF_8)),
        output, null);
    return JSON.readTree(output.toByteArray());
  }

  @Test
  void handsEveryRecordInOrderAndReportsNoFailure() throws IOException {
    RecordedChanges changes = new RecordedChanges("none");

    JsonNode response = handle(changes, streamRecord("1", "INSERT"),
        streamRecord("2", "MODIFY"));

    assertEquals(0, response.path("batchItemFailures").size());
    assertEquals(List.of("1", "2"), changes.received.stream()
        .map(ChangeRecord::sequenceNumber).toList());
  }

  @Test
  void stopsAtTheFirstFailureAndReportsOnlyIt() throws IOException {
    RecordedChanges changes = new RecordedChanges("2");

    JsonNode response = handle(changes, streamRecord("1", "INSERT"),
        streamRecord("2", "INSERT"), streamRecord("3", "INSERT"));

    assertEquals(1, response.path("batchItemFailures").size());
    assertEquals("2", response.path("batchItemFailures").get(0)
        .path("itemIdentifier").asText());
    assertEquals(2, changes.received.size());
  }

  @Test
  void answersAnEmptyBatch() throws IOException {
    JsonNode response = handle(new RecordedChanges("none"));

    assertTrue(response.path("batchItemFailures").isArray());
    assertEquals(0, response.path("batchItemFailures").size());
  }

  @Test
  void readsTheTextAttributesOfTheNewImage() throws IOException {
    RecordedChanges changes = new RecordedChanges("none");

    handle(changes, streamRecord("7", "INSERT"));

    ChangeRecord received = changes.received.get(0);
    assertTrue(received.isInsert());
    assertEquals(Optional.of("item-7"), received.text("pk"));
    assertEquals(Optional.empty(), received.text("total"));
    assertEquals(Optional.empty(), received.text("missing"));
  }

  @Test
  void requiresEveryPartOfTheRecordAndTheHandler() {
    JsonNode image = JSON.createObjectNode();
    assertThrows(NullPointerException.class,
        () -> new ChangeRecord(null, "INSERT", image));
    assertThrows(NullPointerException.class,
        () -> new ChangeRecord("1", null, image));
    assertThrows(NullPointerException.class,
        () -> new ChangeRecord("1", "INSERT", null));
    RecordedChanges recorded = new RecordedChanges("none");
    assertThrows(NullPointerException.class,
        () -> new StreamHandler(null, recorded));
    assertThrows(NullPointerException.class,
        () -> new StreamHandler(JSON, null));
  }
}
