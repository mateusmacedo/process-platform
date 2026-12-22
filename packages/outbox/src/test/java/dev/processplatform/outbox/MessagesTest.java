package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class MessagesTest {

  @Test
  void publishesTheTypesWithSchemaInTheContracts() {
    assertTrue(Messages.withSchemas().published("run.start-requested.v1"));
    assertFalse(Messages.withSchemas().published("column.locked.v1"));
  }

  @Test
  void publishesTheInternalCommandsOfTheService() {
    Messages messages = Messages
        .withSchemasAndCommands(Set.of("run.cancel-requested.v1"));

    assertTrue(messages.published("run.cancel-requested.v1"));
    assertTrue(messages.published("run.closed.v1"));
    assertFalse(messages.published("run.started.v1"));
  }

  @Test
  void needsTheCommands() {
    assertThrows(NullPointerException.class,
        () -> Messages.withSchemasAndCommands(null));
  }

  @Test
  void writesTheSortableInstantWithAFixedWidth() {
    assertEquals("2026-12-10T12:00:00.500000000Z",
        ItemAttributes.sortable(Instant.parse("2026-12-10T12:00:00.5Z")));
  }

  @Test
  void readsTheKeyOfAnItem() {
    Map<String, AttributeValue> item = Samples.pending(Samples.start());

    assertEquals(ItemAttributes.keyOf("WS#w-1#OUTBOX#e-1", "EVENT"),
        ItemAttributes.keyOf(item));
  }

  @Test
  void readsTheTextAndTheNumbersOfAStreamImage() throws Exception {
    Map<String, AttributeValue> item = StreamImage.itemOf(new ObjectMapper()
        .readTree("{\"pk\":{\"S\":\"WS#w-1#OUTBOX#e-1\"},"
            + "\"aggregateVersion\":{\"N\":\"8\"},\"flag\":{\"BOOL\":true}}"));

    assertEquals(Map.of("pk", AttributeValue.fromS("WS#w-1#OUTBOX#e-1"),
        "aggregateVersion", AttributeValue.fromN("8")), item);
  }

  @Test
  void needsTheTableAndTheBus() {
    assertThrows(NullPointerException.class,
        () -> new OutboxSettings(null, "arn"));
    assertThrows(IllegalArgumentException.class,
        () -> new OutboxSettings("t", " "));
  }
}
