package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.HTTPS_URL;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;

class ChangeWebhookTest {

  private static final WebhookId ID = new WebhookId("sub-1");

  private final Scenario scenario = new Scenario();

  private ChangeWebhook useCase() {
    return new ChangeWebhook(scenario.grants(), scenario.store,
        scenario.store, CLOCK, false);
  }

  private ChangeWebhook.Command command(String name, long revision,
      IdempotencyKey key) {
    return new ChangeWebhook.Command(WORKSPACE, ID, key, revision, name,
        HTTPS_URL, List.of("run.closed.v1"), false);
  }

  @Test
  void changesTheDefinitionAndBumpsTheRevision() {
    scenario.store.seed(Scenario.subscription(ID, 1));

    WebhookSubscription changed = useCase()
        .execute(command("Novo nome", 1, KEY)).await().indefinitely();

    assertEquals("Novo nome", changed.definition().name());
    assertEquals(2, changed.revision());
    assertFalse(changed.definition().enabled());
    assertEquals(2, scenario.store.subscription(WORKSPACE, ID)
        .orElseThrow().revision());
  }

  @Test
  void staleRevisionIsRefused() {
    scenario.store.seed(Scenario.subscription(ID, 3));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> useCase().execute(command("Novo", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void unknownSubscriptionIsNotFound() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> useCase().execute(command("Novo", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void subscriptionBeingRemovedRefusesChanges() {
    scenario.store.seed(Scenario.subscription(ID, 1).markedForRemoval());

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> useCase().execute(command("Novo", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.WEBHOOK_REMOVAL_PENDING, error.code());
  }

  @Test
  void replayWithTheSameKeyReturnsTheCurrentSubscription() {
    scenario.store.seed(Scenario.subscription(ID, 1));
    ChangeWebhook change = useCase();
    change.execute(command("Novo", 1, KEY)).await().indefinitely();

    WebhookSubscription replay = change.execute(command("Novo", 1, KEY))
        .await().indefinitely();

    assertEquals(2, replay.revision());
  }

  @Test
  void replayWithAnotherBodyIsRefused() {
    scenario.store.seed(Scenario.subscription(ID, 1));
    ChangeWebhook change = useCase();
    change.execute(command("Novo", 1, KEY)).await().indefinitely();

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> change.execute(command("Outro", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void replayAfterTheSubscriptionIsGoneIsNotFound() {
    scenario.store.seed(Scenario.subscription(ID, 1));
    ChangeWebhook change = useCase();
    change.execute(command("Novo", 1, KEY)).await().indefinitely();
    scenario.store.remove(scenario.store.subscription(WORKSPACE, ID)
        .orElseThrow(), someReceipt()).await().indefinitely();

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> change.execute(command("Novo", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void invalidNameIsRefusedWithTheField() {
    scenario.store.seed(Scenario.subscription(ID, 1));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> useCase().execute(command("", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.WEBHOOK_INVALID, error.code());
    assertEquals("name", error.fields().get(0).name());
  }

  @Test
  void refusesWithoutManagePermission() {
    Scenario withoutPermission = new Scenario(EnumSet.noneOf(
        IntegrationPermission.class));
    withoutPermission.store.seed(Scenario.subscription(ID, 1));
    ChangeWebhook change = new ChangeWebhook(withoutPermission.grants(),
        withoutPermission.store, withoutPermission.store, CLOCK, false);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> change.execute(command("Novo", 1, KEY))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertEquals(1, withoutPermission.store.subscription(WORKSPACE, ID)
        .orElseThrow().revision());
  }

  private IdempotencyReceipt someReceipt() {
    return IdempotencyReceipt.of(WORKSPACE, Scenario.ACTOR,
        new IdempotencyKey("other"), "x", "x", CLOCK.instant());
  }
}
