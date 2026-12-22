package dev.processplatform.integration.consumer.floci;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.application.service.RedeliverDelivery;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.RetryPolicy;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;

/**
 * A retentativa contra o Floci: a falha agenda a próxima tentativa no índice da
 * varredura, a varredura a republica no relógio injetado, e o esgotamento leva
 * a entrega a falha. O reenvio manual mantém o mesmo webhook-id.
 */
@Tag("floci")
class FlociRetryFlowTest extends FlociDeliveryScenario {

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
  void aFailedAttemptIsScheduledAndTheSweepDeliversTheNextOne()
      throws Exception {
    subscribe(receiver.url("/hook"));
    receiver.respondWith(500);
    DeliveryAttempt first = deliverOnce(allowing(receiver));

    WebhookDelivery failed = stateOf(first);
    assertEquals(DeliveryState.PENDING, failed.state());
    assertEquals(1, failed.attempts());
    assertEquals(500, failed.lastStatusCode());
    assertTrue(failed.nextAttemptAt().isAfter(clock.instant()));

    receiver.respondWith(200);
    clock.moveTo(failed.nextAttemptAt().plusSeconds(1));
    sweep();
    invoke(deliveriesHandler(allowing(receiver)), deliveriesUrl,
        drainDeliveries(1));

    assertEquals(2, receiver.requests().size());
    assertEquals(first.delivery().value(),
        receiver.requests().get(1).headers().get("webhook-id"));
    assertEquals(DeliveryState.DELIVERED, stateOf(first).state());
    assertEquals(2, stateOf(first).attempts());
  }

  @Test
  void anExhaustedDeliveryFailsLeavesTheSweepAndIsRedeliveredWithTheSameId()
      throws Exception {
    CreateWebhook.Created created = subscribe(receiver.url("/hook"));
    receiver.respondWith(500);
    DeliveryAttempt first = deliverOnce(allowing(receiver));

    WebhookDelivery current = stateOf(first);
    for (int round = 0; round < 20
        && current.state() == DeliveryState.PENDING; round++) {
      clock.moveTo(current.nextAttemptAt().plusSeconds(1));
      sweep();
      invoke(deliveriesHandler(allowing(receiver)), deliveriesUrl,
          drainDeliveries(1));
      current = stateOf(first);
    }

    assertEquals(DeliveryState.FAILED, current.state());
    assertEquals(RetryPolicy.MAX_ATTEMPTS, current.attempts());
    assertEquals(500, current.lastStatusCode());
    assertTrue(dueFarAhead(first).isEmpty());

    receiver.respondWith(200);
    redeliver.execute(new RedeliverDelivery.Command(workspace,
        created.subscription().id(), first.delivery(),
        new IdempotencyKey("redeliver-" + run))).await().atMost(WAIT);
    clock.moveTo(clock.instant().plus(1, ChronoUnit.SECONDS));
    sweep();
    invoke(deliveriesHandler(allowing(receiver)), deliveriesUrl,
        drainDeliveries(1));

    WebhookDelivery again = stateOf(first);
    assertEquals(DeliveryState.DELIVERED, again.state());
    assertEquals(RetryPolicy.MAX_ATTEMPTS + 1, again.attempts());
    String lastId = receiver.requests().get(receiver.requests().size() - 1)
        .headers().get("webhook-id");
    assertEquals(first.delivery().value(), lastId);
  }

}
