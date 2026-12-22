package dev.processplatform.integration.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.smallrye.mutiny.Uni;

class SweepDueDeliveriesTest {

  private static final Instant NOW = Scenario.NOW;
  private static final WebhookId WEBHOOK = new WebhookId("sub-1");

  private final Scenario scenario = new Scenario();
  private final List<DeliveryAttempt> queued = new ArrayList<>();

  @BeforeEach
  void seedDeliveries() {
    seed("1765972800000-dlv1", DeliveryState.PENDING,
        NOW.minus(Duration.ofMinutes(1)));
    seed("1765972800000-dlv2", DeliveryState.PENDING,
        NOW.minus(Duration.ofMinutes(2)));
    seed("1765972800000-dlv3", DeliveryState.PENDING,
        NOW.plus(Duration.ofHours(1)));
    seed("1765972800000-dlv4", DeliveryState.DELIVERED, null);
  }

  @Test
  void reservesEachDueDeliveryAndQueuesItsAttempt() {
    assertEquals(2, sweep(50));

    assertEquals(2, queued.size());
    Instant lease = NOW.plus(Duration.ofMinutes(5));
    queued.forEach(attempt -> assertEquals(lease, attempt.dueAt()));
    assertEquals(lease, stored("1765972800000-dlv2").nextAttemptAt());
    assertEquals(DeliveryState.PENDING, stored("1765972800000-dlv2").state());
  }

  @Test
  void aSecondSweepDoesNotQueueTheSameDeliveryAgain() {
    sweep(50);

    assertEquals(0, sweep(50));
    assertEquals(2, queued.size());
  }

  @Test
  void respectsTheLimitOfOneSweep() {
    assertEquals(1, sweep(1));

    assertEquals(1, queued.size());
  }

  @Test
  void doesNothingWhenNoDeliveryIsDue() {
    scenario.store.clear();

    assertEquals(0, sweep(50));
    assertEquals(0, queued.size());
  }

  private int sweep(int limit) {
    SweepDueDeliveries sweep = new SweepDueDeliveries(scenario.store,
        this::publish, Scenario.CLOCK, limit);
    return sweep.execute().await().indefinitely();
  }

  private Uni<Void> publish(DeliveryAttempt attempt) {
    queued.add(attempt);
    return Uni.createFrom().voidItem();
  }

  private void seed(String id, DeliveryState state, Instant nextAttemptAt) {
    scenario.store.seed(new WebhookDelivery(new DeliveryId(id),
        Scenario.WORKSPACE,
        WEBHOOK, "evt-" + id, WebhookEvent.CARD_CREATED, NOW, "{}", state, 0,
        null, null, null, nextAttemptAt, NOW));
  }

  private WebhookDelivery stored(String id) {
    return scenario.store.delivery(Scenario.WORKSPACE, WEBHOOK,
        new DeliveryId(id)).orElseThrow();
  }
}
