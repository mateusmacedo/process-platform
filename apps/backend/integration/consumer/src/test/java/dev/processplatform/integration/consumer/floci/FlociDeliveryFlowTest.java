package dev.processplatform.integration.consumer.floci;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.integration.consumer.adapters.out.queue.DeliveryMessages;
import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import software.amazon.awssdk.services.sqs.model.Message;

/**
 * A entrega de ponta a ponta contra o Floci: o evento entra na inbox, o fan-out
 * põe a entrega na fila, o envio assinado chega ao receptor local e a entrega
 * fica entregue. Uma mesma entrada repetida não gera outra entrega nem outra
 * chamada.
 */
@Tag("floci")
class FlociDeliveryFlowTest extends FlociDeliveryScenario {

  private FlociReceiver receiver;

  @BeforeEach
  void startReceiver() throws IOException {
    receiver = new FlociReceiver();
  }

  @AfterEach
  void stopReceiver() {
    receiver.close();
  }

  @Test
  void aCardMovedEventIsDeliveredOnceAndTheReceiverCanVerifyIt()
      throws Exception {
    CreateWebhook.Created created = subscribe(receiver.url("/hook"));
    DeliveryAttempt attempt = deliverOnce(allowing(receiver));

    assertEquals(1, receiver.requests().size());
    FlociReceiver.Request request = receiver.requests().get(0);
    assertEquals("POST", request.method());
    assertEquals(attempt.delivery().value(),
        request.headers().get("webhook-id"));
    String timestamp = request.headers().get("webhook-timestamp");
    assertEquals(clock.instant().getEpochSecond(), Long.parseLong(timestamp));
    assertEquals(expectedSignature(created.secret(), attempt.delivery().value(),
        timestamp, request.body()), request.headers().get("webhook-signature"));
    assertEnvelope(request.body());
    JsonNode body = JSON.readTree(request.body());
    assertEquals("card.moved", body.path("event").asText());
    assertEquals("c-2", body.path("data").path("toColumnId").asText());
    assertEquals(DeliveryState.DELIVERED, stateOf(attempt).state());
    assertEquals(1, stateOf(attempt).attempts());
  }

  @Test
  void theSameEventReceivedTwiceMakesOneDeliveryAndOneCall() throws Exception {
    subscribe(receiver.url("/hook"));
    String event = busEvent("evt-repeated-" + run);
    sendToInbox(event);
    sendToInbox(event);
    invoke(inboxHandler, inboxUrl, drainInbox(2));
    List<Message> messages = drainDeliveries(2);

    String response = invoke(deliveriesHandler(allowing(receiver)),
        deliveriesUrl, messages);

    assertEquals(2, messages.size());
    assertEquals(0, JSON.readTree(response).path("batchItemFailures").size());
    assertEquals(1, receiver.requests().size());
    DeliveryAttempt attempt = DeliveryMessages.decode(messages.get(0).body());
    assertEquals(1, stateOf(attempt).attempts());
    assertEquals(DeliveryState.DELIVERED, stateOf(attempt).state());
  }
}
