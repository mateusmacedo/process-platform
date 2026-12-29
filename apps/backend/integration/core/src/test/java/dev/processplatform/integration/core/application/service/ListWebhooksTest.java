package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.smallrye.mutiny.Uni;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;

class ListWebhooksTest {

  @Test
  void listsOnlyTheSubscriptionsOfTheWorkspace() {
    Scenario scenario = new Scenario();
    scenario.store.seed(Scenario.subscription(new WebhookId("sub-1"), 1));
    WebhookSubscription elsewhere = new WebhookSubscription(
        new WebhookId("sub-2"), new WorkspaceId("w-2"),
        Scenario.definition(), "ref", 1, false, Scenario.ACTOR, Scenario.ACTOR,
        Scenario.NOW, Scenario.NOW);
    scenario.store.seed(elsewhere);

    var listed = new ListWebhooks(scenario.grants(), scenario.store)
        .execute(WORKSPACE).await().indefinitely();

    assertEquals(1, listed.size());
    assertEquals("sub-1", listed.get(0).id().value());
  }

  @Test
  void refusesWithoutManagePermission() {
    Scenario scenario = new Scenario(EnumSet.noneOf(
        IntegrationPermission.class));

    Uni<?> pending = new ListWebhooks(scenario.grants(), scenario.store)
        .execute(WORKSPACE);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }
}
