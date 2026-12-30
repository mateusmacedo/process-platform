package dev.processplatform.integration.consumer.adapters.in.queue;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.application.service.StubWorkspaceStatus;
import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.application.service.DeletedWorkspaces;
import dev.processplatform.integration.consumer.CapturedLog;
import dev.processplatform.integration.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.integration.consumer.adapters.out.queue.DeliveryMessages;
import dev.processplatform.integration.core.application.service.AttemptDelivery;
import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import io.smallrye.mutiny.Uni;

class DeliveriesHandlerTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final DeliveryId DELIVERY = new DeliveryId(
      "1765972800000-dlv1");
  private static final String SECRET = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";

  private final ObjectMapper json = new ObjectMapper();
  private final Scenario scenario = new Scenario();
  private final List<OutboundWebhook> sent = new ArrayList<>();
  private boolean senderDown;
  private DeliveriesHandler handler;

  @BeforeEach
  void prepare() {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    scenario.store.store(Scenario.WORKSPACE, WEBHOOK,
        WebhookSecret.parse(SECRET)).await().indefinitely();
    scenario.store
        .seed(new WebhookDelivery(DELIVERY, Scenario.WORKSPACE, WEBHOOK,
            "evt-1", WebhookEvent.CARD_CREATED, Scenario.NOW, "{}",
            DeliveryState.PENDING, 0, null, null, null, Scenario.NOW,
            Scenario.NOW));
    WebhookSender sender = request -> {
      if (senderDown) {
        return Uni.createFrom().failure(new IllegalStateException("envio"));
      }
      sent.add(request);
      return Uni.createFrom().item(new SendResult.Responded(200, "ok"));
    };
    handler = new DeliveriesHandler(json, new AttemptDelivery(scenario.store,
        scenario.store, scenario.store, sender, Scenario.CLOCK, () -> 0.5,
        NoWorkspaceDeleted.check()));
  }

  @Test
  void sendsTheAttemptAndReportsNoFailure() throws Exception {
    assertEquals(List.of(), failures(run(sqsRecord("m-1", message(0)))));
    assertEquals(1, sent.size());
    assertEquals(DeliveryState.DELIVERED, scenario.store
        .delivery(Scenario.WORKSPACE, WEBHOOK, DELIVERY).orElseThrow().state());
  }

  @Test
  void acknowledgesAnAttemptThatNoLongerMatchesTheDelivery() throws Exception {
    assertEquals(List.of(), failures(run(sqsRecord("m-2", message(5)))));
    assertEquals(0, sent.size());
  }

  @Test
  void reportsAMessageThatCannotBeReadAsFailed() throws Exception {
    assertEquals(List.of("m-3"), failures(run(sqsRecord("m-3", "{\"x\":1}"))));
  }

  @Test
  void reportsAnInfrastructureFailureSoItIsDeliveredAgain() throws Exception {
    senderDown = true;

    assertEquals(List.of("m-4"), failures(run(sqsRecord("m-4", message(0)))));
  }

  @Test
  void refusesTheAttemptOfADeletedWorkspaceWithoutSendingIt() throws Exception {
    InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
    closures.markClosed(new WorkspaceClosure(Scenario.WORKSPACE, Scenario.ACTOR,
        "evt-9", Scenario.NOW)).await().indefinitely();
    handler = new DeliveriesHandler(json, new AttemptDelivery(scenario.store,
        scenario.store, scenario.store,
        request -> Uni.createFrom().failure(new AssertionError("enviou")),
        Scenario.CLOCK, () -> 0.5,
        new DeletedWorkspaces(closures, new StubWorkspaceStatus())));

    try (CapturedLog log = CapturedLog.of(DeliveriesHandler.class);
        MeasureLines measures = MeasureLines.capture()) {
      assertEquals(List.of(), failures(run(sqsRecord("m-1", message(0)))));

      assertTrue(log.messages().contains("Effect refused: workspace deleted"
          + " effect=webhook workspaceId=" + Scenario.WORKSPACE.value()));
      JsonNode refusal = json
          .readTree(measures.of("DeletedWorkspaceRefusals").getFirst());
      assertEquals("webhook", refusal.path("effect").asText());
      assertEquals(1, refusal.path("DeletedWorkspaceRefusals").asInt());
      assertFalse(String.join("\n", log.messages()).contains(SECRET));
    }
  }

  private String message(int attempts) {
    return DeliveryMessages.encode(new DeliveryAttempt(Scenario.WORKSPACE,
        WEBHOOK, DELIVERY, attempts, Scenario.NOW));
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
