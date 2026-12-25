package dev.processplatform.integration.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import io.smallrye.mutiny.Uni;

class FanOutEventTest {

  private static final Instant OCCURRED = Instant.parse("2026-12-17T11:59:00Z");
  private static final String CARD_CREATED = "card.created.v1";

  private final Scenario scenario = new Scenario();
  private final List<DeliveryAttempt> queued = new ArrayList<>();
  private FanOutEvent fanOut;

  @BeforeEach
  void subscriptions() {
    fanOut = new FanOutEvent(scenario.store, scenario.store, this::publish,
        Scenario.CLOCK);
    scenario.store.seed(Scenario.subscription(new WebhookId("sub-1"), 1));
    scenario.store.seed(subscription("sub-2", "Só execuções", "run.closed.v1",
        true, false));
    scenario.store.seed(subscription("sub-3", "Desligada", CARD_CREATED, false,
        false));
    scenario.store.seed(subscription("sub-4", "Removendo", CARD_CREATED, true,
        true));
  }

  @Test
  void createsOneDeliveryAndOneAttemptForEachMatchingSubscription() {
    assertEquals(1, fanOut.execute(event("evt-1", CARD_CREATED))
        .await().indefinitely());

    assertEquals(1, queued.size());
    DeliveryAttempt attempt = queued.get(0);
    assertEquals(new WebhookId("sub-1"), attempt.webhook());
    assertEquals(0, attempt.attempts());
    DeliveryState state = scenario.store.delivery(Scenario.WORKSPACE,
        attempt.webhook(), attempt.delivery()).orElseThrow().state();
    assertEquals(DeliveryState.PENDING, state);
  }

  @Test
  void ignoresAnEventTypeThatTheServiceDoesNotSubscribe() {
    assertEquals(0, fanOut.execute(event("evt-1", "invoice.paid.v1"))
        .await().indefinitely());

    assertTrue(queued.isEmpty());
  }

  @Test
  void theMessageSentByARunReachesWhoSubscribesToItsPublicName() {
    scenario.store.seed(subscription("sub-5", "Mensagens", "message.sent.v1",
        true, false));

    assertEquals(1, fanOut.execute(event("evt-9", "run.message-sent.v1"))
        .await().indefinitely());

    DeliveryAttempt attempt = queued.get(0);
    assertEquals(new WebhookId("sub-5"), attempt.webhook());
    assertEquals(WebhookEvent.MESSAGE_SENT,
        scenario.store.delivery(Scenario.WORKSPACE, attempt.webhook(),
            attempt.delivery()).orElseThrow().eventType());
  }

  @Test
  void doesNothingWhenTheWorkspaceHasNoSubscription() {
    scenario.store.clear();

    assertEquals(0, fanOut.execute(event("evt-1", CARD_CREATED))
        .await().indefinitely());

    assertTrue(queued.isEmpty());
  }

  @Test
  void aRepeatedEventReusesTheDeliveryAndQueuesTheAttemptAgain() {
    fanOut.execute(event("evt-1", CARD_CREATED)).await().indefinitely();
    fanOut.execute(event("evt-1", CARD_CREATED)).await().indefinitely();

    assertEquals(2, queued.size());
    DeliveryId first = queued.get(0).delivery();
    assertEquals(first, queued.get(1).delivery());
    assertEquals(1, queued.stream().map(DeliveryAttempt::delivery)
        .distinct().count());
  }

  private Uni<Void> publish(DeliveryAttempt attempt) {
    queued.add(attempt);
    return Uni.createFrom().voidItem();
  }

  private static FanOutEvent.InboundEvent event(String eventId, String type) {
    return new FanOutEvent.InboundEvent(eventId, type, Scenario.WORKSPACE,
        OCCURRED, "{\"boardId\":\"b-1\"}");
  }

  private static WebhookSubscription subscription(String id, String name,
      String event, boolean enabled, boolean removal) {
    WebhookDefinition definition = WebhookDefinition.of(name,
        Scenario.HTTPS_URL, List.of(event), enabled, false);
    WebhookSubscription subscription = WebhookSubscription.create(
        Scenario.WORKSPACE, new WebhookId(id), definition, "ref-" + id,
        Scenario.ACTOR, Scenario.NOW);
    return removal ? subscription.markedForRemoval() : subscription;
  }
}
