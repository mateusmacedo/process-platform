package dev.processplatform.integration.consumer.config;

import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.AttemptDelivery;
import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.application.service.StubWorkspaceStatus;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import io.smallrye.mutiny.Uni;

/**
 * A ligação de produção confere o workspace: o caso de uso montado pela raiz de
 * composição recusa o efeito quando o {@code access} diz que ele foi excluído.
 */
class DeletedWorkspaceWiringTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final DeliveryId DELIVERY = new DeliveryId(
      "1765972800000-dlv1");

  private final Scenario scenario = new Scenario();
  private final List<OutboundWebhook> sent = new ArrayList<>();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  @Test
  void theAttemptDeliveryDoesNotSendForAWorkspaceTheAccessSaysIsDeleted() {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    scenario.store.store(WORKSPACE, WEBHOOK,
        WebhookSecret.parse("whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw"))
        .await().indefinitely();
    scenario.store.seed(new WebhookDelivery(DELIVERY, WORKSPACE, WEBHOOK,
        "evt-1", WebhookEvent.CARD_CREATED, NOW, "{\"boardId\":\"b-1\"}",
        DeliveryState.PENDING, 0, null, null, null, NOW, NOW));
    status.deleted();
    WebhookSender sender = request -> {
      sent.add(request);
      return Uni.createFrom().item(new SendResult.Responded(200, "ok"));
    };
    AttemptDelivery attemptDelivery = new UseCases().attemptDelivery(
        scenario.store, scenario.store, scenario.store, sender, CLOCK,
        new InMemoryWorkspaceClosures(), status);

    AttemptDelivery.Outcome outcome = attemptDelivery
        .execute(new DeliveryAttempt(WORKSPACE, WEBHOOK, DELIVERY, 0, NOW))
        .await().indefinitely();

    assertEquals(AttemptDelivery.Outcome.WORKSPACE_DELETED, outcome);
    assertEquals(0, sent.size());
  }
}
