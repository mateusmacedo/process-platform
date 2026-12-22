package dev.processplatform.integration.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.application.service.SweepDueDeliveries;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.smallrye.mutiny.Uni;

class DeliverySweepHandlerTest {

  @Test
  void republishesTheDueDeliveriesWhenItRuns() {
    Scenario scenario = new Scenario();
    WebhookId webhook = new WebhookId("sub-1");
    scenario.store
        .seed(new WebhookDelivery(new DeliveryId("1765972800000-dlv1"),
            Scenario.WORKSPACE, webhook, "evt-1", WebhookEvent.CARD_CREATED,
            Scenario.NOW, "{}", DeliveryState.PENDING, 0, null, null, null,
            Scenario.NOW.minus(Duration.ofMinutes(1)), Scenario.NOW));
    List<DeliveryAttempt> queued = new ArrayList<>();
    DeliverySweepHandler handler = new DeliverySweepHandler(
        new SweepDueDeliveries(scenario.store,
            attempt -> {
              queued.add(attempt);
              return Uni.createFrom().voidItem();
            },
            Scenario.CLOCK, SweepDueDeliveries.DEFAULT_LIMIT));

    handler.handleRequest(new ByteArrayInputStream(new byte[0]),
        new ByteArrayOutputStream(), null);

    assertEquals(1, queued.size());
  }
}
