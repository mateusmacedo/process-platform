package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookPayload;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.ContractSchemas;

class WebhookEnvelopeContractTest {

  private static final String ENVELOPE = WebhookPayload.ENVELOPE_TYPE;

  private final ObjectMapper json = new ObjectMapper();
  private final ContractSchemas contracts = new ContractSchemas();

  @Test
  void theRenderedEnvelopePassesTheContractSchema() throws Exception {
    JsonNode body = json.readTree(WebhookPayload.render(delivery(
        "{\"fromColumnId\":\"c-1\",\"toColumnId\":\"c-2\",\"position\":\"a0\"}")));

    assertEquals(List.of(), contracts.refusals(ENVELOPE, body));
  }

  @Test
  void theEnvelopeOfASentMessageCarriesItsPublicName() throws Exception {
    JsonNode body = json.readTree(WebhookPayload.render(
        delivery(WebhookEvent.MESSAGE_SENT,
            "{\"runId\":\"r-1\",\"messageName\":\"pagamento\","
                + "\"values\":{\"valor\":10}}")));

    assertEquals("message.sent", body.path("event").asText());
    assertEquals(List.of(), contracts.refusals(ENVELOPE, body));
  }

  @Test
  void theSchemaRefusesAnEnvelopeThatCarriesTheEventNameAsType()
      throws Exception {
    ObjectNode body = (ObjectNode) json.readTree(
        WebhookPayload.render(delivery("{\"toColumnId\":\"c-2\"}")));
    body.put("type", "card.moved.v1");

    assertFalse(contracts.refusals(ENVELOPE, body).isEmpty());
  }

  @Test
  void theSchemaRefusesAnEnvelopeWithAnInternalField() throws Exception {
    ObjectNode body = (ObjectNode) json.readTree(
        WebhookPayload.render(delivery("{\"toColumnId\":\"c-2\"}")));
    body.put("attempts", 2);

    assertFalse(contracts.refusals(ENVELOPE, body).isEmpty());
  }

  private static WebhookDelivery delivery(String data) {
    return delivery(WebhookEvent.CARD_MOVED, data);
  }

  private static WebhookDelivery delivery(WebhookEvent event, String data) {
    return WebhookDelivery.pending(new DeliveryId("1765972800000-dlv1"),
        new WorkspaceId("w-1"), new WebhookId("sub-1"), "evt-1",
        event, Instant.parse("2026-12-17T11:59:00Z"), data,
        Instant.parse("2026-12-17T12:00:00Z"));
  }
}
