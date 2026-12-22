package dev.processplatform.outbox;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** Eventos e itens de exemplo, no formato dos exemplos do {@code contracts}. */
final class Samples {

  static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  static final OutboxSettings SETTINGS = new OutboxSettings("board-test",
      "arn:aws:events:us-east-1:000000000000:event-bus/domain-test");
  static final ChangeLog.Entry CHANGE = new ChangeLog.Entry("card",
      ChangeLog.Scope.NONE.withBoard("b-1").withCard("c-1"));
  static final String START_BODY = "{\"runId\":\"r-1\",\"cardId\":\"c-1\","
      + "\"boardId\":\"b-1\",\"bindingKey\":\"contract-review\","
      + "\"bindingVersion\":3,\"processId\":\"p-1\",\"processVersion\":5,"
      + "\"milestones\":[],\"trigger\":\"manual\"}";

  private Samples() {
  }

  static OutboxEvent start() {
    return start(START_BODY);
  }

  static OutboxEvent start(String body) {
    return new OutboxEvent("e-1", "run.start-requested.v1", "w-1", "c-1", 8,
        "p-ana", "corr-1", "k-1", "board", "2026-12-10T11:59:00.25Z", body);
  }

  /** Um comando interno do {@code run}, sem esquema no {@code contracts}. */
  static OutboxEvent cancel() {
    return new OutboxEvent("e-2", "run.cancel-requested.v1", "w-1", "r-1", 4,
        "p-ana", "corr-2", "k-2", "run", "2026-12-10T11:59:00Z",
        "{\"runId\":\"r-1\"}");
  }

  static Map<String, AttributeValue> pending(OutboxEvent event) {
    return OutboxItem.of("w-1", event, NOW.minusSeconds(300),
        NOW.plusSeconds(60),
        Messages.withSchemasAndCommands(Set.of(event.type())), CHANGE);
  }
}
