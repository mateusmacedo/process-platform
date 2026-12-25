package dev.processplatform.integration.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;

class InboxHandlerTest {

  private static final String EVENT = "{\"detail-type\":\"card.created.v1\","
      + "\"detail\":{\"eventId\":\"evt-1\",\"workspaceId\":\"w-1\","
      + "\"correlationId\":\"corr-1\","
      + "\"occurredAt\":\"2026-12-17T11:59:00Z\",\"body\":{\"boardId\":\"b-1\","
      + "\"cardId\":\"c-1\"}}}";

  private final ObjectMapper json = new ObjectMapper();
  private final Scenario scenario = new Scenario();
  private final List<DeliveryAttempt> queued = new ArrayList<>();
  private final Map<String, Object> seen = new HashMap<>();
  private boolean queueDown;
  private InboxHandler handler;

  @BeforeEach
  void subscribe() {
    scenario.store.seed(Scenario.subscription(new WebhookId("sub-1"), 1));
    handler = new InboxHandler(json, new FanOutEvent(scenario.store,
        scenario.store, this::publish, Scenario.CLOCK));
  }

  @Test
  void measuresTheAgeOfTheEventWhenItArrives() throws Exception {
    List<String> lines = new ArrayList<>();
    Clock tenSecondsLater = Clock.fixed(
        Instant.parse("2026-12-17T11:59:10Z"), ZoneOffset.UTC);
    handler = new InboxHandler(json, new FanOutEvent(scenario.store,
        scenario.store, this::publish, Scenario.CLOCK),
        new MetricLines("integration-consumer", tenSecondsLater, lines::add),
        tenSecondsLater);

    run(sqsRecord("m-1", EVENT));

    assertEquals(1, lines.size());
    JsonNode age = json.readTree(lines.get(0));
    assertEquals(10000, age.path("MessageAge").asLong());
    assertEquals("card.created.v1", age.path("messageType").asText());
  }

  @Test
  void leavesNoMeasureForAMessageThatIsNotABusEvent() throws Exception {
    List<String> lines = new ArrayList<>();
    handler = new InboxHandler(json, new FanOutEvent(scenario.store,
        scenario.store, this::publish, Scenario.CLOCK),
        new MetricLines("integration-consumer", Scenario.CLOCK, lines::add),
        Scenario.CLOCK);

    run(sqsRecord("m-1", "{\"detail-type\":\"card.created.v1\"}"));

    assertEquals(List.of(), lines);
  }

  @Test
  void fansAValidEventOutAndReportsNoFailure() throws Exception {
    assertEquals(List.of(), failures(run(sqsRecord("m-1", EVENT))));
    assertEquals(1, queued.size());
  }

  @Test
  void reportsAMessageThatIsNotABusEventAsFailedSoItGoesToTheDlq()
      throws Exception {
    assertEquals(List.of("m-2"), failures(run(sqsRecord("m-2", "{}"))));
  }

  @Test
  void reportsAMessageWhoseBodyIsNotJsonAsFailed() throws Exception {
    assertEquals(List.of("m-3"), failures(run(sqsRecord("m-3", "não é json"))));
  }

  @Test
  void reportsAMessageWhoseFanOutFailsSoItIsDeliveredAgain() throws Exception {
    queueDown = true;

    assertEquals(List.of("m-1"), failures(run(sqsRecord("m-1", EVENT))));
  }

  @Test
  void acknowledgesAnEventTheServiceDoesNotSubscribe() throws Exception {
    String other = EVENT.replace("card.created.v1", "invoice.paid.v1");

    assertEquals(List.of(), failures(run(sqsRecord("m-4", other))));
    assertTrue(queued.isEmpty());
  }

  @Test
  void keepsGoingAfterAFailedRecord() throws Exception {
    assertEquals(List.of("m-5"), failures(run(sqsRecord("m-5", "{}"),
        sqsRecord("m-6", EVENT))));
    assertEquals(1, queued.size());
  }

  @Test
  void keepsTheKeysOfTheEventInTheLogOnlyWhileItIsHandled() throws Exception {
    run(sqsRecord("m-1", EVENT));

    assertEquals(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "corr-1", LogContext.CARD_ID, "c-1"), seen);
    assertNull(MDC.get(LogContext.OPERATION_ID));
  }

  private Uni<Void> publish(DeliveryAttempt attempt) {
    for (String key : List.of(LogContext.WORKSPACE_ID,
        LogContext.OPERATION_ID, LogContext.CARD_ID)) {
      seen.put(key, MDC.get(key));
    }
    if (queueDown) {
      return Uni.createFrom().failure(new IllegalStateException("fila fora"));
    }
    queued.add(attempt);
    return Uni.createFrom().voidItem();
  }

  private ObjectNode sqsRecord(String messageId, String body) {
    ObjectNode sqsEntry = json.createObjectNode();
    sqsEntry.put("messageId", messageId);
    sqsEntry.put("body", body);
    return sqsEntry;
  }

  private JsonNode run(ObjectNode... records) throws Exception {
    ArrayNode array = json.createArrayNode();
    for (ObjectNode sqsEntry : records) {
      array.add(sqsEntry);
    }
    ObjectNode batch = json.createObjectNode();
    batch.set("Records", array);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        json.writeValueAsBytes(batch)), out, null);
    return json.readTree(out.toString(StandardCharsets.UTF_8));
  }

  private static List<String> failures(JsonNode response) {
    List<String> ids = new ArrayList<>();
    response.path("batchItemFailures")
        .forEach(item -> ids.add(item.path("itemIdentifier").asText()));
    return ids;
  }
}
