package dev.processplatform.integration.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WebhookSignature;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import io.smallrye.mutiny.Uni;

class AttemptDeliveryTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final DeliveryId DELIVERY = new DeliveryId(
      "1765972800000-dlv1");
  private static final String SECRET = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
  private static final Instant NOW = Scenario.NOW;

  private final Scenario scenario = new Scenario();
  private final List<OutboundWebhook> sent = new ArrayList<>();
  private SendResult answer = new SendResult.Responded(200, "ok");
  private Runnable beforeAnswer = () -> {
  };

  @BeforeEach
  void seedSubscriptionAndSecret() {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    scenario.store.store(Scenario.WORKSPACE, WEBHOOK,
        WebhookSecret.parse(SECRET)).await().indefinitely();
  }

  @Test
  void deliversASignedEnvelopeAndMarksTheDeliveryAsDelivered() {
    seedDelivery(0, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.DELIVERED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    OutboundWebhook request = sent.get(0);
    assertEquals(DELIVERY.value(), request.messageId());
    assertEquals(NOW.getEpochSecond(), request.timestamp());
    assertTrue(request.body().startsWith("{\"id\":\"" + DELIVERY.value()
        + "\",\"type\":\"integration.webhook-event.v1\",\"event\":\"card.created\","
        + "\"version\":1,"));
    assertEquals(WebhookSignature.sign(WebhookSecret.parse(SECRET),
        DELIVERY.value(), NOW.getEpochSecond(), request.body()),
        request.signature());
    WebhookDelivery stored = stored();
    assertEquals(DeliveryState.DELIVERED, stored.state());
    assertEquals(1, stored.attempts());
    assertEquals(200, stored.lastStatusCode());
    assertNull(stored.nextAttemptAt());
  }

  @Test
  void schedulesTheNextAttemptWhenTheDestinationAnswersServerError() {
    seedDelivery(0, DeliveryState.PENDING, NOW);
    answer = new SendResult.Responded(500, "indisponível");

    assertEquals(AttemptDelivery.Outcome.RETRY_SCHEDULED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    WebhookDelivery stored = stored();
    assertEquals(DeliveryState.PENDING, stored.state());
    assertEquals(1, stored.attempts());
    assertEquals(500, stored.lastStatusCode());
    assertEquals(NOW.plus(Duration.ofMinutes(1)), stored.nextAttemptAt());
  }

  @Test
  void failsTheDeliveryWhenTheLastAllowedAttemptFails() {
    seedDelivery(7, DeliveryState.PENDING, NOW);
    answer = new SendResult.Responded(500, "erro");

    assertEquals(AttemptDelivery.Outcome.FAILED,
        attempt().execute(message(7, NOW)).await().indefinitely());

    WebhookDelivery stored = stored();
    assertEquals(DeliveryState.FAILED, stored.state());
    assertEquals(8, stored.attempts());
    assertNull(stored.nextAttemptAt());
  }

  @Test
  void retriesWhenTheDestinationCannotBeReached() {
    seedDelivery(0, DeliveryState.PENDING, NOW);
    answer = new SendResult.Failed("timeout_conexao");

    assertEquals(AttemptDelivery.Outcome.RETRY_SCHEDULED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals("timeout_conexao", stored().lastResponseSummary());
    assertNull(stored().lastStatusCode());
  }

  @Test
  void failsWithoutRetryWhenTheDestinationIsRefused() {
    seedDelivery(0, DeliveryState.PENDING, NOW);
    answer = new SendResult.Refused("destino_recusado");

    assertEquals(AttemptDelivery.Outcome.FAILED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals(DeliveryState.FAILED, stored().state());
    assertEquals("destino_recusado", stored().lastResponseSummary());
    assertNull(stored().nextAttemptAt());
  }

  @Test
  void failsWithoutSendingWhenTheSubscriptionWasRemoved() {
    scenario.store.clear();
    seedDelivery(0, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.FAILED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals(0, sent.size());
    assertEquals("inscricao_removida", stored().lastResponseSummary());
  }

  @Test
  void failsWithoutSendingWhenTheSubscriptionIsDisabled() {
    scenario.store.clear();
    WebhookDefinition disabled = WebhookDefinition.of("Desligada",
        Scenario.HTTPS_URL, List.of("card.created.v1"), false, false);
    scenario.store.seed(WebhookSubscription.create(Scenario.WORKSPACE, WEBHOOK,
        disabled, "ref-1", Scenario.ACTOR, NOW));
    seedDelivery(0, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.FAILED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals(0, sent.size());
    assertEquals("inscricao_desligada", stored().lastResponseSummary());
  }

  @Test
  void retriesWhenTheSecretIsMissing() {
    scenario.store.clear();
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    seedDelivery(0, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.RETRY_SCHEDULED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals(0, sent.size());
    assertEquals("segredo_indisponivel", stored().lastResponseSummary());
  }

  @Test
  void skipsAMessageForAnAttemptThatAlreadyHappened() {
    seedDelivery(1, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.SKIPPED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals(0, sent.size());
    assertEquals(1, stored().attempts());
  }

  @Test
  void skipsAMessageForADeliveryThatAlreadyFinished() {
    seedDelivery(2, DeliveryState.DELIVERED, null);

    assertEquals(AttemptDelivery.Outcome.SKIPPED,
        attempt().execute(message(2, NOW)).await().indefinitely());

    assertEquals(0, sent.size());
  }

  @Test
  void skipsAMessageForADeliveryThatDoesNotExist() {
    assertEquals(AttemptDelivery.Outcome.SKIPPED,
        attempt().execute(message(0, NOW)).await().indefinitely());

    assertEquals(0, sent.size());
  }

  @Test
  void countsARedeliveryAsOneMoreAttempt() {
    seedDelivery(8, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.DELIVERED,
        attempt().execute(message(8, NOW)).await().indefinitely());

    assertEquals(9, stored().attempts());
  }

  @Test
  void reportsAConflictWhenAnotherWriterMovedTheDeliveryWhileSending() {
    seedDelivery(0, DeliveryState.PENDING, NOW);
    beforeAnswer = () -> scenario.store.seed(stored()
        .reserved(NOW.plus(Duration.ofMinutes(6))));

    assertEquals(AttemptDelivery.Outcome.CONFLICT,
        attempt().execute(message(0, NOW)).await().indefinitely());
  }

  @Test
  void refusesAMessageWhoseDueInstantDoesNotMatchTheStoredOne() {
    seedDelivery(0, DeliveryState.PENDING, NOW);

    assertEquals(AttemptDelivery.Outcome.SKIPPED,
        attempt().execute(message(0, NOW.plusSeconds(1)))
            .await().indefinitely());

    assertEquals(0, sent.size());
  }

  private AttemptDelivery attempt() {
    WebhookSender sender = request -> {
      beforeAnswer.run();
      sent.add(request);
      return Uni.createFrom().item(answer);
    };
    return new AttemptDelivery(scenario.store, scenario.store, scenario.store,
        sender, Scenario.CLOCK, () -> 0.5, NoWorkspaceDeleted.check());
  }

  private void seedDelivery(int attempts, DeliveryState state, Instant dueAt) {
    scenario.store.seed(new WebhookDelivery(DELIVERY, Scenario.WORKSPACE,
        WEBHOOK, "evt-1", WebhookEvent.CARD_CREATED, NOW,
        "{\"boardId\":\"b-1\"}",
        state, attempts, null, null, null, dueAt, NOW));
  }

  private static DeliveryAttempt message(int attempts, Instant dueAt) {
    return new DeliveryAttempt(Scenario.WORKSPACE, WEBHOOK, DELIVERY, attempts,
        dueAt);
  }

  private WebhookDelivery stored() {
    return scenario.store.delivery(Scenario.WORKSPACE, WEBHOOK, DELIVERY)
        .orElseThrow();
  }
}
