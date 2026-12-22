package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookId;

class RemoveWebhookTest {

  private static final WebhookId ID = new WebhookId("sub-1");

  private final Scenario scenario = new Scenario();

  private RemoveWebhook useCase(Scenario over) {
    return new RemoveWebhook(over.grants(), over.store, over.store,
        over.store, CLOCK);
  }

  private RemoveWebhook.Command command(WebhookId id, long revision,
      IdempotencyKey key) {
    return new RemoveWebhook.Command(WORKSPACE, id, key, revision);
  }

  private void seedWithSecret() {
    scenario.store.seed(Scenario.subscription(ID, 1));
    scenario.store.store(WORKSPACE, ID, Scenario.anySecret())
        .await().indefinitely();
  }

  @Test
  void removesTheSubscriptionSecretAndKeepsTheReceipt() {
    seedWithSecret();

    useCase(scenario).execute(command(ID, 1, KEY)).await().indefinitely();

    assertTrue(scenario.store.subscription(WORKSPACE, ID).isEmpty());
    assertEquals(0, scenario.store.secretCount());
    assertEquals(1, scenario.store.receiptCount());
  }

  @Test
  void staleRevisionIsRefusedAndNothingIsMarked() {
    seedWithSecret();

    var pending = useCase(scenario).execute(command(ID, 9, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
    assertFalse(scenario.store.subscription(WORKSPACE, ID)
        .orElseThrow().removalPending());
  }

  @Test
  void unknownSubscriptionIsNotFound() {
    var pending = useCase(scenario).execute(command(ID, 1, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void failedSecretRemovalLeavesTheSubscriptionMarkedAndRetryCompletes() {
    seedWithSecret();
    scenario.store.failSecretRemove();

    var pending = useCase(scenario).execute(command(ID, 1, KEY));
    assertThrows(IllegalStateException.class, () -> awaitResult(pending));

    assertTrue(scenario.store.subscription(WORKSPACE, ID)
        .orElseThrow().removalPending());
    scenario.store.stopFailing();

    useCase(scenario).execute(command(ID, 1, KEY)).await().indefinitely();

    assertTrue(scenario.store.subscription(WORKSPACE, ID).isEmpty());
  }

  @Test
  void replayWithTheSameKeyAfterRemovalSucceeds() {
    seedWithSecret();
    RemoveWebhook remove = useCase(scenario);
    remove.execute(command(ID, 1, KEY)).await().indefinitely();

    remove.execute(command(ID, 1, KEY)).await().indefinitely();

    assertEquals(1, scenario.store.receiptCount());
  }

  @Test
  void reusingTheKeyForAnotherSubscriptionIsRefused() {
    seedWithSecret();
    RemoveWebhook remove = useCase(scenario);
    remove.execute(command(ID, 1, KEY)).await().indefinitely();
    WebhookId other = new WebhookId("sub-2");
    scenario.store.seed(Scenario.subscription(other, 1));

    var pending = remove.execute(command(other, 1, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void refusesWithoutManagePermission() {
    Scenario withoutPermission = new Scenario(EnumSet.noneOf(
        IntegrationPermission.class));
    withoutPermission.store.seed(Scenario.subscription(ID, 1));

    var pending = useCase(withoutPermission).execute(command(ID, 1, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }

}
