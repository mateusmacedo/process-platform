package dev.playground.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.smallrye.mutiny.Uni;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class LogContextTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  @AfterEach
  void clearTheMdc() {
    LogContext.clear();
    MDC.remove("other");
  }

  @Test
  void putsTheKnownKeysWithValueAndTakesThemOutOnClose() {
    Map<String, String> fields = new HashMap<>();
    fields.put(LogContext.WORKSPACE_ID, "w-1");
    fields.put(LogContext.CARD_ID, "");
    fields.put(LogContext.RUN_ID, null);
    fields.put("password", "secret");

    try (LogContext scope = LogContext.open(fields)) {
      assertEquals("w-1", MDC.get(LogContext.WORKSPACE_ID));
      assertNull(MDC.get(LogContext.CARD_ID));
      assertNull(MDC.get(LogContext.RUN_ID));
      assertNull(MDC.get("password"));
    }

    assertNull(MDC.get(LogContext.WORKSPACE_ID));
  }

  @Test
  void dropsTheKeysLeftByAnUnfinishedScope() {
    LogContext.open(Map.of(LogContext.CARD_ID, "c-old"));

    LogContext.open(Map.of(LogContext.WORKSPACE_ID, "w-2"));

    assertNull(MDC.get(LogContext.CARD_ID));
    assertEquals("w-2", MDC.get(LogContext.WORKSPACE_ID));
  }

  @Test
  void keepsTheKeysOfOtherLibraries() {
    MDC.put("other", "kept");

    LogContext.open(Map.of(LogContext.RUN_ID, "r-1")).close();

    assertEquals("kept", MDC.get("other"));
  }

  @Test
  void readsTheKeysOfABusMessage() {
    ObjectNode body = JSON.createObjectNode().put("cardId", "c-1")
        .put("runId", "r-1").put("activationId", "a-1");

    Map<String, String> fields = LogContext.ofMessage("w-1", "corr-1", body);

    assertEquals(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "corr-1", LogContext.CARD_ID, "c-1",
        LogContext.RUN_ID, "r-1", LogContext.ACTIVATION_ID, "a-1"), fields);
  }

  @Test
  void leavesEmptyTheKeysABodyDoesNotCite() {
    Map<String, String> fields = LogContext.ofMessage("w-1", "corr-1",
        null);

    assertEquals("", fields.get(LogContext.CARD_ID));
    assertEquals("", fields.get(LogContext.ACTIVATION_ID));
  }

  @Test
  void readsTheKeysOfAnOutboxEvent() {
    Map<String, String> fields = OutboxItem.logFieldsOf(Map.of(
        "workspaceId", AttributeValue.fromS("w-1"),
        "correlationId", AttributeValue.fromS("corr-1"),
        "body", AttributeValue.fromS("{\"runId\":\"r-1\"}")), JSON);

    assertEquals("w-1", fields.get(LogContext.WORKSPACE_ID));
    assertEquals("corr-1", fields.get(LogContext.OPERATION_ID));
    assertEquals("r-1", fields.get(LogContext.RUN_ID));
  }

  @Test
  void leavesOutTheKeysOfAnUnreadableOutboxEvent() {
    Map<String, String> fields = OutboxItem.logFieldsOf(Map.of(
        "workspaceId", AttributeValue.fromN("1"),
        "body", AttributeValue.fromS("{not json")), JSON);

    assertEquals("", fields.get(LogContext.WORKSPACE_ID));
    assertEquals("", fields.get(LogContext.OPERATION_ID));
    assertEquals("", fields.get(LogContext.RUN_ID));
  }

  @Test
  void runsTheSynchronousPartOfTheWorkWithTheKeys() {
    String seen = LogContext
        .within(Map.of(LogContext.RUN_ID, "r-9"),
            () -> Uni.createFrom().item(() -> MDC.get(LogContext.RUN_ID)))
        .await().atMost(PATIENCE).toString();

    assertEquals("r-9", seen);
    assertNull(MDC.get(LogContext.RUN_ID));
  }

  @Test
  void failsTheWorkThatThrowsBeforeAnswering() {
    Uni<String> work = LogContext.within(Map.of(), () -> {
      throw new IllegalStateException("boom");
    });

    assertThrows(IllegalStateException.class,
        () -> work.await().atMost(PATIENCE));
    assertNull(MDC.get(LogContext.RUN_ID));
  }
}
