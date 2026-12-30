package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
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
  void readsTheOtherResourcesABodyCites() {
    ObjectNode body = JSON.createObjectNode().put("taskId", "t-1")
        .put("boardId", "b-1").put("processId", "p-1")
        .put("incidentId", "incident-1").put("childRunId", "r-1.a-1")
        .put("connectionId", "cn-1").put("suggestionId", "sg-1")
        .put("partnerId", " ");

    Map<String, String> fields = LogContext.ofMessage("w-1", "corr-1", body);

    assertEquals("t-1", fields.get(LogContext.TASK_ID));
    assertEquals("b-1", fields.get(LogContext.BOARD_ID));
    assertEquals("p-1", fields.get(LogContext.PROCESS_ID));
    assertEquals("incident-1", fields.get(LogContext.INCIDENT_ID));
    assertEquals("r-1.a-1", fields.get(LogContext.CHILD_RUN_ID));
    assertEquals("cn-1", fields.get(LogContext.CONNECTION_ID));
    assertEquals("sg-1", fields.get(LogContext.SUGGESTION_ID));
    assertFalse(fields.containsKey(LogContext.PARTNER_ID));
  }

  @Test
  void putsEveryListedKeyInTheMdcAndTakesAllOut() {
    Map<String, String> fields = new HashMap<>();
    for (String key : LogContext.KEYS) {
      fields.put(key, "value of " + key);
    }

    try (LogContext scope = LogContext.open(fields)) {
      for (String key : LogContext.KEYS) {
        assertEquals("value of " + key, MDC.get(key));
      }
    }

    for (String key : LogContext.KEYS) {
      assertNull(MDC.get(key));
    }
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
  void readsTheWorkspaceTheCardAndTheRunOfTheRoute() {
    Map<String, String> parameters = Map.of("workspaceId", "w-1", "cardId",
        "c-1", "runId", "r-1", "other", "x");

    Map<String, String> fields = LogContext.ofRoute(parameters::get,
        "req-1");

    assertEquals("w-1", fields.get(LogContext.WORKSPACE_ID));
    assertEquals("c-1", fields.get(LogContext.CARD_ID));
    assertEquals("r-1", fields.get(LogContext.RUN_ID));
    assertEquals("req-1", fields.get(LogContext.OPERATION_ID));
    assertFalse(fields.containsKey("other"));
    assertFalse(fields.containsKey(LogContext.TASK_ID));
  }

  @Test
  void readsTheOtherResourcesOfTheRoute() {
    Map<String, String> parameters = Map.of("workspaceId", "w-1", "taskId",
        "t-1", "partnerId", "pt-1", "connectionId", "");

    Map<String, String> fields = LogContext.ofRoute(parameters::get,
        "req-1");

    assertEquals("t-1", fields.get(LogContext.TASK_ID));
    assertEquals("pt-1", fields.get(LogContext.PARTNER_ID));
    assertFalse(fields.containsKey(LogContext.CONNECTION_ID));
    assertFalse(fields.containsKey(LogContext.BOARD_ID));
  }

  @Test
  void readsTheKeysOfTheOutboxItemInAStreamImage() {
    ObjectNode image = JSON.createObjectNode();
    image.putObject("workspaceId").put("S", "w-1");
    image.putObject("correlationId").put("S", "corr-1");
    image.putObject("body").put("S", "{\"cardId\":\"c-1\"}");

    Map<String, String> fields = LogContext.ofStreamImage(image, JSON);

    assertEquals("w-1", fields.get(LogContext.WORKSPACE_ID));
    assertEquals("corr-1", fields.get(LogContext.OPERATION_ID));
    assertEquals("c-1", fields.get(LogContext.CARD_ID));
  }

  @Test
  void leavesEmptyTheKeysOfAnImageOutsideTheOutbox() {
    ObjectNode image = JSON.createObjectNode();
    image.putObject("pk").put("S", "WS#w-1#BOARD#b-1");

    Map<String, String> fields = LogContext.ofStreamImage(image, JSON);

    assertEquals("", fields.get(LogContext.WORKSPACE_ID));
    assertEquals("", fields.get(LogContext.OPERATION_ID));
    assertEquals("", fields.get(LogContext.CARD_ID));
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
  void keepsTheKeysOnlyDuringTheSynchronousWork() {
    List<Object> seen = new ArrayList<>();

    LogContext.during(Map.of(LogContext.RUN_ID, "r-9"),
        () -> seen.add(MDC.get(LogContext.RUN_ID)));

    assertEquals(List.of("r-9"), seen);
    assertNull(MDC.get(LogContext.RUN_ID));
  }

  @Test
  void givesBackTheKeysThatWereInPlaceBeforeTheWork() {
    List<Object> seen = new ArrayList<>();
    LogContext.open(Map.of(LogContext.WORKSPACE_ID, "w-1"));

    LogContext.during(Map.of(LogContext.RUN_ID, "r-9"),
        () -> seen.add(MDC.get(LogContext.WORKSPACE_ID)));

    assertNull(seen.getFirst());
    assertEquals("w-1", MDC.get(LogContext.WORKSPACE_ID));
    assertNull(MDC.get(LogContext.RUN_ID));
  }

  @Test
  void addsKeysToTheOnesInPlaceOnlyDuringTheWork() {
    List<Object> seen = new ArrayList<>();
    LogContext.open(Map.of(LogContext.RUN_ID, "r-1",
        LogContext.INCIDENT_ID, "incident-1"));

    LogContext.adding(Map.of(LogContext.CHILD_RUN_ID, "r-1.a-1",
        LogContext.INCIDENT_ID, "incident-2"), () -> {
          seen.add(MDC.get(LogContext.RUN_ID));
          seen.add(MDC.get(LogContext.CHILD_RUN_ID));
          seen.add(MDC.get(LogContext.INCIDENT_ID));
        });

    assertEquals(List.of("r-1", "r-1.a-1", "incident-2"), seen);
    assertEquals("r-1", MDC.get(LogContext.RUN_ID));
    assertEquals("incident-1", MDC.get(LogContext.INCIDENT_ID));
    assertNull(MDC.get(LogContext.CHILD_RUN_ID));
  }

  @Test
  void givesBackTheKeysWhenTheWorkFails() {
    LogContext.open(Map.of(LogContext.RUN_ID, "r-1"));
    Runnable broken = () -> {
      throw new IllegalStateException("boom");
    };
    Map<String, String> more = Map.of(LogContext.TASK_ID, "t-1");

    assertThrows(IllegalStateException.class,
        () -> LogContext.adding(more, broken));
    assertThrows(IllegalStateException.class,
        () -> LogContext.during(more, broken));

    assertEquals("r-1", MDC.get(LogContext.RUN_ID));
    assertNull(MDC.get(LogContext.TASK_ID));
  }

  @Test
  void failsTheWorkThatThrowsBeforeAnswering() {
    Uni<String> work = LogContext.within(Map.of(), () -> {
      throw new IllegalStateException("boom");
    });

    UniAwait<String> awaiting = work.await();

    assertThrows(IllegalStateException.class,
        () -> awaiting.atMost(PATIENCE));
    assertNull(MDC.get(LogContext.RUN_ID));
  }
}
