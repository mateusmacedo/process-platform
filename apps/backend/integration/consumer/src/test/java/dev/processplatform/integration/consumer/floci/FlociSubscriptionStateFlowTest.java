package dev.processplatform.integration.consumer.floci;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.consumer.adapters.out.queue.DeliveryMessages;
import dev.processplatform.integration.core.application.service.ChangeWebhook;
import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.application.service.RemoveWebhook;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import software.amazon.awssdk.services.sqs.model.Message;

/**
 * A inscrição muda entre o fan-out e a entrega: a entrega é pulada, o resultado
 * fica registrado, e o receptor não recebe nada.
 */
@Tag("floci")
class FlociSubscriptionStateFlowTest extends FlociDeliveryScenario {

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
  void aSubscriptionDisabledAfterTheFanOutIsSkippedWithItsResult()
      throws Exception {
    CreateWebhook.Created created = subscribe(receiver.url("/hook"));
    List<Message> messages = queuedAfterFanOut();

    change.execute(new ChangeWebhook.Command(workspace,
        created.subscription().id(), new IdempotencyKey("disable-" + run),
        created.subscription().revision(), "Teste Floci",
        receiver.url("/hook"), List.of(EVENT), false)).await().atMost(WAIT);
    invoke(deliveriesHandler(allowing(receiver)), deliveriesUrl, messages);

    assertSkipped(messages, "inscricao_desligada");
  }

  @Test
  void aSubscriptionRemovedAfterTheFanOutIsSkippedWithItsResult()
      throws Exception {
    CreateWebhook.Created created = subscribe(receiver.url("/hook"));
    List<Message> messages = queuedAfterFanOut();

    remove.execute(new RemoveWebhook.Command(workspace,
        created.subscription().id(), new IdempotencyKey("remove-" + run),
        created.subscription().revision())).await().atMost(WAIT);
    invoke(deliveriesHandler(allowing(receiver)), deliveriesUrl, messages);

    assertSkipped(messages, "inscricao_removida");
  }

  private List<Message> queuedAfterFanOut() throws IOException {
    sendToInbox(busEvent("evt-" + run));
    invoke(inboxHandler, inboxUrl, drainInbox(1));
    List<Message> messages = drainDeliveries(1);
    assertEquals(1, messages.size());
    return messages;
  }

  private void assertSkipped(List<Message> messages, String reason)
      throws IOException {
    DeliveryAttempt attempt = DeliveryMessages.decode(messages.get(0).body());
    WebhookDelivery skipped = stateOf(attempt);
    assertEquals(DeliveryState.FAILED, skipped.state());
    assertEquals(reason, skipped.lastResponseSummary());
    assertTrue(receiver.requests().isEmpty());
  }
}
