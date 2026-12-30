package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import io.smallrye.mutiny.Uni;

class AttemptDeliveryDeletedWorkspaceTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final DeliveryId DELIVERY = new DeliveryId(
      "1765972800000-dlv1");

  private final Scenario scenario = new Scenario();
  private final List<OutboundWebhook> sent = new ArrayList<>();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  @BeforeEach
  void seedASendableDelivery() {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    scenario.store.store(WORKSPACE, WEBHOOK,
        WebhookSecret.parse("whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw"))
        .await().indefinitely();
    scenario.store.seed(new WebhookDelivery(DELIVERY, WORKSPACE, WEBHOOK,
        "evt-1", WebhookEvent.CARD_CREATED, NOW, "{\"boardId\":\"b-1\"}",
        DeliveryState.PENDING, 0, null, null, null, NOW, NOW));
  }

  private AttemptDelivery.Outcome attempt() {
    WebhookSender sender = request -> {
      sent.add(request);
      return Uni.createFrom().item(new SendResult.Responded(200, "ok"));
    };
    return new AttemptDelivery(scenario.store, scenario.store, scenario.store,
        sender, Scenario.CLOCK, () -> 0.5,
        new DeletedWorkspaces(closures, status))
        .execute(new DeliveryAttempt(WORKSPACE, WEBHOOK, DELIVERY, 0, NOW))
        .await().indefinitely();
  }

  private WebhookDelivery stored() {
    return scenario.store.delivery(WORKSPACE, WEBHOOK, DELIVERY).orElseThrow();
  }

  private void assertNotSent(AttemptDelivery.Outcome outcome) {
    assertEquals(AttemptDelivery.Outcome.WORKSPACE_DELETED, outcome);
    assertEquals(0, sent.size());
    assertEquals(DeliveryState.FAILED, stored().state());
    assertEquals("espaco_excluido", stored().lastResponseSummary());
  }

  @Test
  void doesNotSendForAWorkspaceMarkedAsDeleted() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, ACTOR, "evt-1", NOW))
        .await().indefinitely();

    assertNotSent(attempt());
  }

  @Test
  void doesNotSendForAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertNotSent(attempt());
  }

  @Test
  void keepsTheAttemptUnspentWhenTheStatusIsNotAnswered() {
    status.unavailable();

    IntegrationError failure = assertThrows(IntegrationError.class,
        this::attempt);

    assertEquals(IntegrationError.Code.WORKSPACE_STATUS_UNAVAILABLE,
        failure.code());
    assertEquals(0, sent.size());
    assertEquals(0, stored().attempts());
    assertEquals(DeliveryState.PENDING, stored().state());
    assertEquals(NOW, stored().nextAttemptAt());
  }
}
