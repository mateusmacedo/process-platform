package dev.processplatform.run.worker.adapters.in.queue;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import software.amazon.awssdk.services.sqs.model.Message;

/** Mensagens e configurações de exemplo da fila de entrada. */
final class InboxSamples {

  static final String QUEUE_URL = "http://floci:4566/000000000000/run-inbox";
  static final String START = "run.start-requested.v1";
  static final ObjectMapper MAPPER = new ObjectMapper();

  record Settings(boolean enabled, Optional<String> queueUrl,
      Duration waitTime, int maxMessages, Duration messageDeadline,
      Duration drainTimeout) implements InboxSettings {

    Settings withDeadline(Duration deadline) {
      return new Settings(enabled, queueUrl, waitTime, maxMessages, deadline,
          drainTimeout);
    }

    Settings withDrain(Duration drain) {
      return new Settings(enabled, queueUrl, waitTime, maxMessages,
          messageDeadline, drain);
    }
  }

  private InboxSamples() {
  }

  static Settings reading() {
    return new Settings(true, Optional.of(QUEUE_URL), Duration.ofSeconds(20),
        10, Duration.ofSeconds(5), Duration.ofSeconds(5));
  }

  static Settings off() {
    return new Settings(false, Optional.empty(), Duration.ofSeconds(20), 10,
        Duration.ofSeconds(5), Duration.ofSeconds(5));
  }

  /** O envelope do ADR 0032, como o publicador o põe no barramento. */
  static ObjectNode envelope(String type, String eventId, String actor) {
    ObjectNode detail = MAPPER.createObjectNode().put("eventId", eventId)
        .put("type", type).put("workspaceId", "ws-1")
        .put("aggregateId", "card-1").put("aggregateVersion", 2)
        .put("actor", actor).put("correlationId", "corr-1")
        .put("causationId", "key-1").put("origin", "board")
        .put("occurredAt", "2026-12-10T12:00:00Z");
    detail.putObject("body").put("runId", "run-1");
    return detail;
  }

  /** O evento do EventBridge que a regra entrega na fila, com o envelope. */
  static String event(String detailType, ObjectNode detail) {
    ObjectNode event = MAPPER.createObjectNode().put("version", "0")
        .put("id", "eb-1").put("detail-type", detailType)
        .put("source", "board");
    event.set("detail", detail);
    return event.toString();
  }

  static String event(String type, String eventId) {
    return event(type, envelope(type, eventId, "person-1"));
  }

  static Message message(String receipt, String body) {
    return Message.builder().messageId("m-" + receipt).receiptHandle(receipt)
        .body(body)
        .attributesWithStrings(Map.of("ApproximateReceiveCount", "1"))
        .build();
  }
}
