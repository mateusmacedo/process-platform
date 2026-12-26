package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class OutboxChainTest {

  private static final String AUTOMATION = "auto-1";

  @Test
  void aPersonEventHasNoChainAndTheOldConstructorKeepsIt() {
    OutboxEvent event = Samples.start();

    assertEquals(0, event.chainDepth());
    assertNull(event.automationId());
  }

  @Test
  void anAutomationEventCarriesItsDepthAndAutomation() {
    OutboxEvent event = chained(2, AUTOMATION);

    assertEquals(2, event.chainDepth());
    assertEquals(AUTOMATION, event.automationId());
  }

  @Test
  void publishesTheChainInTheMessage() {
    ObjectNode message = chained(2, AUTOMATION).message().orElseThrow();

    assertEquals(2, message.path("chainDepth").asInt());
    assertTrue(message.path("chainDepth").isIntegralNumber());
    assertEquals(AUTOMATION, message.path("automationId").asText());
  }

  @Test
  void publishesDepthZeroAndNoAutomationForAPerson() {
    ObjectNode message = Samples.start().message().orElseThrow();

    assertEquals(0, message.path("chainDepth").asInt());
    assertFalse(message.has("automationId"));
  }

  @Test
  void refusesANegativeDepth() {
    assertThrows(IllegalArgumentException.class, () -> chained(-1, AUTOMATION));
  }

  @Test
  void refusesABlankAutomation() {
    assertThrows(IllegalArgumentException.class, () -> chained(1, " "));
  }

  @Test
  void refusesAnAutomationWithoutDepth() {
    assertThrows(IllegalArgumentException.class, () -> chained(0, AUTOMATION));
  }

  @Test
  void acceptsTheDepthOfAChainWithoutAutomation() {
    OutboxEvent event = chained(1, null);

    assertEquals(1, event.message().orElseThrow().path("chainDepth").asInt());
    assertFalse(event.message().orElseThrow().has("automationId"));
  }

  @Test
  void storesTheChainOnTheItemAndReadsItBack() {
    OutboxEvent event = chained(3, AUTOMATION);
    Map<String, AttributeValue> item = Samples.pending(event);

    assertEquals("3", item.get("chainDepth").n());
    assertEquals(AUTOMATION, item.get("automationId").s());
    assertEquals(event, OutboxItem.eventOf(item).orElseThrow());
  }

  @Test
  void storesNoAutomationAttributeForAPerson() {
    Map<String, AttributeValue> item = Samples.pending(Samples.start());

    assertEquals("0", item.get("chainDepth").n());
    assertFalse(item.containsKey("automationId"));
  }

  @Test
  void readsAnItemWrittenBeforeTheChainAsDepthZero() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.remove("chainDepth");

    assertEquals(Samples.start(), OutboxItem.eventOf(item).orElseThrow());
  }

  @Test
  void refusesAnItemWithAMalformedDepth() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(chained(1, AUTOMATION)));
    item.put("chainDepth", AttributeValue.builder().n("um").build());

    assertTrue(OutboxItem.eventOf(item).isEmpty());
  }

  @Test
  void readsTheDepthOfAChainWithoutAutomation() {
    OutboxEvent event = chained(3, null);

    assertEquals(event,
        OutboxItem.eventOf(Samples.pending(event)).orElseThrow());
  }

  @Test
  void refusesAnItemWhoseChainIsInconsistent() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(chained(3, AUTOMATION)));
    item.put("chainDepth", AttributeValue.builder().n("0").build());

    assertTrue(OutboxItem.eventOf(item).isEmpty());
  }

  @Test
  void refusesAnItemWithABlankStoredAutomation() {
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(chained(1, AUTOMATION)));
    item.put("automationId", AttributeValue.builder().s(" ").build());

    assertTrue(OutboxItem.eventOf(item).isEmpty());
  }

  private static OutboxEvent chained(int depth, String automation) {
    return new OutboxEvent("e-1", "run.closed.v1", "w-1", "r-1", 9, "system",
        "corr-1", "k-1", "run", "2026-12-10T11:59:00Z",
        "{\"runId\":\"r-1\"}", depth, automation);
  }
}
