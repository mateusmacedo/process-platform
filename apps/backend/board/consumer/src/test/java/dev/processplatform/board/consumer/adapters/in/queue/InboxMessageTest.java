package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

class InboxMessageTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void readsTheChainOfAnAutomationEffectFromTheBusDetail() {
    InboxMessage message = read(detail().put("chainDepth", 3)
        .put("automationId", "auto-1")).orElseThrow();

    assertEquals(3, message.chainDepth());
    assertEquals(Optional.of("auto-1"), message.automationId());
  }

  @Test
  void aPersonMessageHasNoChain() {
    InboxMessage message = read(detail()).orElseThrow();

    assertEquals(0, message.chainDepth());
    assertEquals(Optional.empty(), message.automationId());
  }

  @Test
  void aNegativeDepthReadsAsZeroAndABlankAutomationAsNone() {
    InboxMessage message = read(detail().put("chainDepth", -2)
        .put("automationId", " ")).orElseThrow();

    assertEquals(0, message.chainDepth());
    assertEquals(Optional.empty(), message.automationId());
  }

  @Test
  void anUnreadableInstantIsLeftOut() {
    InboxMessage message = read(detail().put("occurredAt", "ontem"))
        .orElseThrow();

    assertEquals(Optional.empty(), message.occurredAt());
  }

  @Test
  void anEnvelopeWithoutItsIdentityIsDiscarded() {
    assertFalse(read(detail().put("eventId", "")).isPresent());
  }

  @Test
  void anEnvelopeWithoutTypeWorkspaceOrCorrelationIsDiscarded() {
    assertFalse(readWithType("", detail()).isPresent());
    assertFalse(read(detail().put("workspaceId", "")).isPresent());
    assertFalse(read(detail().put("correlationId", "")).isPresent());
  }

  @Test
  void anEnvelopeWhoseBodyIsNotAnObjectIsDiscarded() {
    ObjectNode event = JSON.createObjectNode();
    event.put("detail-type", "run.closed.v1");
    ObjectNode detail = detail();
    detail.put("body", "texto");
    event.set("detail", detail);

    assertFalse(InboxMessage.of("msg-1", event).isPresent());
  }

  private static Optional<InboxMessage> read(ObjectNode detail) {
    return readWithType("run.closed.v1", detail);
  }

  private static Optional<InboxMessage> readWithType(String type,
      ObjectNode detail) {
    ObjectNode event = JSON.createObjectNode();
    event.put("detail-type", type);
    event.set("detail", detail);
    return InboxMessage.of("msg-1", event);
  }

  private static ObjectNode detail() {
    ObjectNode detail = JSON.createObjectNode();
    detail.put("eventId", "evt-1");
    detail.put("workspaceId", "w-legal");
    detail.put("correlationId", "corr-1");
    detail.put("aggregateVersion", 4);
    detail.put("occurredAt", "2026-12-17T10:00:00Z");
    detail.putObject("body").put("runId", "run-1");
    return detail;
  }
}
