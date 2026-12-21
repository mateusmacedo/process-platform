package dev.playground.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.playground.outbox.LogContext;
import io.smallrye.mutiny.Uni;

class StreamHandlerLogContextTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  /** Guarda as chaves de correlação que estavam no MDC em cada registro. */
  private static final class SeenContext implements Changes {

    private final List<Map<String, Object>> seen = new ArrayList<>();

    @Override
    public Uni<Void> apply(ChangeRecord change) {
      seen.add(Map.of(
          LogContext.WORKSPACE_ID, valueOf(LogContext.WORKSPACE_ID),
          LogContext.OPERATION_ID, valueOf(LogContext.OPERATION_ID),
          LogContext.CARD_ID, valueOf(LogContext.CARD_ID),
          LogContext.RUN_ID, valueOf(LogContext.RUN_ID)));
      return Uni.createFrom().voidItem();
    }

    private static Object valueOf(String key) {
      Object value = MDC.get(key);
      return value == null ? "" : value;
    }
  }

  private static String outboxRecord(String sequence, String body) {
    return """
        {"eventName":"INSERT","dynamodb":{"SequenceNumber":"%s",
        "NewImage":{"pk":{"S":"WS#w-1#OUTBOX#e-%s"},
        "workspaceId":{"S":"w-1"},"correlationId":{"S":"corr-%s"},
        "body":{"S":%s}}}}
        """.formatted(sequence, sequence, sequence,
        JSON.valueToTree(body).toString());
  }

  private static void handle(Changes changes, String... records)
      throws IOException {
    String event = "{\"Records\":[" + String.join(",", records) + "]}";
    new StreamHandler(JSON, changes).handleRequest(
        new ByteArrayInputStream(event.getBytes(StandardCharsets.UTF_8)),
        new ByteArrayOutputStream(), null);
  }

  @Test
  void handlesEachOutboxRecordWithItsCorrelationKeysInTheMdc()
      throws IOException {
    SeenContext changes = new SeenContext();

    handle(changes,
        outboxRecord("1", "{\"cardId\":\"c-1\",\"runId\":\"r-1\"}"),
        outboxRecord("2", "not json"));

    assertEquals(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "corr-1", LogContext.CARD_ID, "c-1",
        LogContext.RUN_ID, "r-1"), changes.seen.get(0));
    assertEquals(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "corr-2", LogContext.CARD_ID, "",
        LogContext.RUN_ID, ""), changes.seen.get(1));
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
  }
}
