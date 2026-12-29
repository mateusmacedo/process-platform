package dev.processplatform.integration.core.domain.model;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.application.service.Scenario;

class WebhookSubscriptionTest {

  private static final WebhookId ID = new WebhookId("sub-1");
  private static final String REF = "process-platform/test/w-1/sub-1";

  private WebhookDefinition renamed() {
    return WebhookDefinition.of("Novo", "https://hooks.example.com/novo",
        List.of("task.decided.v1"), false, false);
  }

  @Test
  void createStartsAtRevisionOneAndNotRemoving() {
    WebhookSubscription created = WebhookSubscription.create(WORKSPACE, ID,
        Scenario.definition(), REF, ACTOR, NOW);

    assertEquals(1, created.revision());
    assertFalse(created.removalPending());
    assertEquals(ACTOR, created.createdBy());
    assertEquals(REF, created.secretRef());
  }

  @Test
  void changeReplacesTheDefinitionAndBumpsTheRevision() {
    WebhookSubscription subscription = Scenario.subscription(ID, 4);
    Instant later = NOW.plusSeconds(60);

    WebhookSubscription changed = subscription.change(renamed(), ACTOR, later,
        4);

    assertEquals(5, changed.revision());
    assertEquals("Novo", changed.definition().name());
    assertEquals(later, changed.updatedAt());
    assertEquals(NOW, changed.createdAt());
    assertEquals(REF, changed.secretRef());
  }

  @Test
  void changeWithAStaleRevisionIsRefused() {
    WebhookSubscription subscription = Scenario.subscription(ID, 4);

    WebhookDefinition renamed = renamed();
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> subscription.change(renamed, ACTOR, NOW, 3));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void changeOfASubscriptionBeingRemovedIsRefused() {
    WebhookSubscription removing = Scenario.subscription(ID, 4)
        .markedForRemoval();

    WebhookDefinition renamed = renamed();
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> removing.change(renamed, ACTOR, NOW, 4));

    assertEquals(IntegrationError.Code.WEBHOOK_REMOVAL_PENDING, error.code());
  }

  @Test
  void markingForRemovalKeepsTheRevision() {
    WebhookSubscription subscription = Scenario.subscription(ID, 4);

    WebhookSubscription marked = subscription.markedForRemoval();

    assertTrue(marked.removalPending());
    assertEquals(4, marked.revision());
    assertSame(subscription.definition(), marked.definition());
  }

  @Test
  void requireRevisionAcceptsTheCurrentRevisionOnly() {
    WebhookSubscription subscription = Scenario.subscription(ID, 2);

    subscription.requireRevision(2);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> subscription.requireRevision(1));
    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void theLimitIsTwentyPerWorkspace() {
    assertEquals(20, WebhookSubscription.MAX_PER_WORKSPACE);
  }
}
