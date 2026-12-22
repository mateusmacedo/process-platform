package dev.processplatform.outbox;

import static dev.processplatform.outbox.Samples.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class OutboxItemTest {

  @Test
  void writesTheEnvelopeWithThePendingKeysOfAMessage() {
    Map<String, AttributeValue> item = OutboxItem.of("w-1", Samples.start(),
        NOW, NOW.plusSeconds(604800), Messages.withSchemas(), Samples.CHANGE);

    assertEquals("WS#w-1#OUTBOX#e-1", item.get("pk").s());
    assertEquals("EVENT", item.get("sk").s());
    assertEquals("WS#w-1#OUTBOX", item.get("gsi3pk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z#e-1",
        item.get("gsi3sk").s());
    assertEquals("e-1", item.get("eventId").s());
    assertEquals("run.start-requested.v1", item.get("type").s());
    assertEquals("w-1", item.get("workspaceId").s());
    assertEquals("c-1", item.get("aggregateId").s());
    assertEquals("8", item.get("aggregateVersion").n());
    assertEquals("p-ana", item.get("actor").s());
    assertEquals("corr-1", item.get("correlationId").s());
    assertEquals("k-1", item.get("causationId").s());
    assertEquals("board", item.get("origin").s());
    assertEquals("2026-12-10T11:59:00.25Z", item.get("occurredAt").s());
    assertEquals(Samples.START_BODY, item.get("body").s());
    assertEquals(Long.toString(NOW.getEpochSecond() + 604800),
        item.get("expiresAt").n());
  }

  @Test
  void leavesAnInternalFactOutOfThePendingIndex() {
    Map<String, AttributeValue> item = OutboxItem.of("w-1", Samples.cancel(),
        NOW, NOW, Messages.withSchemas(), Samples.CHANGE);

    assertFalse(item.containsKey("gsi3pk"));
    assertFalse(item.containsKey("gsi3sk"));
    assertFalse(OutboxItem.isPending(item));
    assertTrue(OutboxItem.isOutbox(item));
  }

  @Test
  void keepsAnInternalCommandOfTheServiceInThePendingIndex() {
    Map<String, AttributeValue> item = OutboxItem.of("w-1", Samples.cancel(),
        NOW, NOW,
        Messages.withSchemasAndCommands(Set.of("run.cancel-requested.v1")),
        Samples.CHANGE);

    assertTrue(OutboxItem.isPending(item));
  }

  @Test
  void tellsAnOutboxItemFromTheOtherItemsOfTheTable() {
    assertFalse(OutboxItem.isPending(Map.of()));
    assertFalse(OutboxItem.isOutbox(Map.of("pk", AttributeValue.fromS(
        "WS#w-1#OUTBOX#e-1"), "sk", AttributeValue.fromS("CARD"))));
    assertFalse(OutboxItem.isOutbox(Map.of("pk", AttributeValue.fromS(
        "WS#w-1#CARD#c-1"), "sk", AttributeValue.fromS("EVENT"))));
    assertFalse(OutboxItem.isOutbox(Map.of("pk", AttributeValue.fromN("1"),
        "sk", AttributeValue.fromS("EVENT"))));
  }

  @Test
  void readsTheEnvelopeBackFromTheItem() {
    OutboxEvent event = Samples.start();

    assertEquals(Optional.of(event),
        OutboxItem.eventOf(Samples.pending(event)));
  }

  @Test
  void refusesAnItemWithoutAnAttributeOfTheEnvelope() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.remove("correlationId");

    assertEquals(Optional.empty(), OutboxItem.eventOf(item));
  }

  @Test
  void refusesAnItemWithABlankAttribute() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.put("type", AttributeValue.fromS(" "));

    assertEquals(Optional.empty(), OutboxItem.eventOf(item));
  }

  @Test
  void refusesAnItemWithoutTheVersionOfTheAggregate() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.remove("aggregateVersion");

    assertEquals(Optional.empty(), OutboxItem.eventOf(item));
  }

  @Test
  void refusesAnItemWhoseVersionIsNotAWholeNumber() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.put("aggregateVersion", AttributeValue.fromN("1.5"));

    assertEquals(Optional.empty(), OutboxItem.eventOf(item));
  }

  @Test
  void refusesAnItemWhoseVersionIsText() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.put("aggregateVersion", AttributeValue.fromS("8"));

    assertEquals(Optional.empty(), OutboxItem.eventOf(item));
  }
}
