package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.smallrye.mutiny.Uni;
import java.time.Instant;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;

class RedeliverDeliveryTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final DeliveryId DELIVERY = new DeliveryId("1-dlv-a");

  private final Scenario scenario = new Scenario();

  private RedeliverDelivery useCase(Scenario over) {
    return new RedeliverDelivery(over.grants(), over.store, over.store,
        over.store, CLOCK);
  }

  private RedeliverDelivery.Command command(DeliveryId delivery,
      IdempotencyKey key) {
    return new RedeliverDelivery.Command(WORKSPACE, WEBHOOK, delivery, key);
  }

  private void seedDelivery(DeliveryState state) {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    Instant at = Instant.parse("2026-12-16T12:00:00Z");
    WebhookDelivery pending = WebhookDelivery.pending(DELIVERY, WORKSPACE,
        WEBHOOK, "evt-1", WebhookEvent.CARD_MOVED, at, "{}", at);
    scenario.store.seed(new WebhookDelivery(pending.id(), WORKSPACE, WEBHOOK,
        "evt-1", WebhookEvent.CARD_MOVED, at, "{}", state, 2, 500, "falhou",
        null, null, pending.createdAt()));
  }

  @Test
  void reschedulesADeliveredDeliveryForNow() {
    seedDelivery(DeliveryState.DELIVERED);

    WebhookDelivery redelivery = useCase(scenario)
        .execute(command(DELIVERY, KEY)).await().indefinitely();

    assertEquals(DeliveryState.PENDING, redelivery.state());
    assertEquals(NOW, redelivery.nextAttemptAt());
    assertEquals(2, redelivery.attempts());
    assertEquals(DELIVERY, redelivery.id());
    assertEquals(DeliveryState.PENDING, scenario.store
        .delivery(WORKSPACE, WEBHOOK, DELIVERY).orElseThrow().state());
  }

  @Test
  void reschedulesAFailedDelivery() {
    seedDelivery(DeliveryState.FAILED);

    WebhookDelivery redelivery = useCase(scenario)
        .execute(command(DELIVERY, KEY)).await().indefinitely();

    assertEquals(DeliveryState.PENDING, redelivery.state());
  }

  @Test
  void deliveryWithAnOpenAttemptIsRefused() {
    seedDelivery(DeliveryState.IN_PROGRESS);

    Uni<?> pending = useCase(scenario).execute(command(DELIVERY, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.DELIVERY_IN_PROGRESS, error.code());
  }

  @Test
  void replayWithTheSameKeyReturnsTheDelivery() {
    seedDelivery(DeliveryState.DELIVERED);
    RedeliverDelivery redeliver = useCase(scenario);
    redeliver.execute(command(DELIVERY, KEY)).await().indefinitely();

    WebhookDelivery replay = redeliver.execute(command(DELIVERY, KEY))
        .await().indefinitely();

    assertEquals(DELIVERY, replay.id());
  }

  @Test
  void replayWithAnotherDeliveryIsRefused() {
    seedDelivery(DeliveryState.DELIVERED);
    RedeliverDelivery redeliver = useCase(scenario);
    redeliver.execute(command(DELIVERY, KEY)).await().indefinitely();

    Uni<?> pending = redeliver.execute(command(new DeliveryId("1-dlv-b"), KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void unknownDeliveryIsNotFound() {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));

    Uni<?> pending = useCase(scenario).execute(command(DELIVERY, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void unknownSubscriptionIsNotFound() {
    Uni<?> pending = useCase(scenario).execute(command(DELIVERY, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void subscriptionBeingRemovedRefusesRedelivery() {
    seedDelivery(DeliveryState.DELIVERED);
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1).markedForRemoval());

    Uni<?> pending = useCase(scenario).execute(command(DELIVERY, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.WEBHOOK_REMOVAL_PENDING, error.code());
  }

  @Test
  void refusesWithoutManagePermission() {
    Scenario withoutPermission = new Scenario(EnumSet.noneOf(
        IntegrationPermission.class));

    Uni<?> pending = useCase(withoutPermission).execute(command(DELIVERY, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertEquals(0, withoutPermission.store.receiptCount());
  }
}
