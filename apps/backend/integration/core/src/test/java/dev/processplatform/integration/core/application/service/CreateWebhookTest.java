package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.HTTPS_URL;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;

class CreateWebhookTest {

  private final Scenario scenario = new Scenario();

  private CreateWebhook useCase(boolean plainHttp) {
    return new CreateWebhook(scenario.grants(), scenario.store, scenario.store,
        scenario.store, CLOCK, plainHttp,
        new CreateWebhook.Generators(scenario.ids(), scenario.secrets()));
  }

  private CreateWebhook.Command command(String name, String url,
      Boolean enabled, IdempotencyKey key) {
    return new CreateWebhook.Command(WORKSPACE, key, name, url,
        List.of("card.moved.v1"), enabled);
  }

  @Test
  void createsTheSubscriptionAndReturnsTheSecretOnce() {
    CreateWebhook.Created created = useCase(false)
        .execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely();

    assertEquals("Financeiro", created.subscription().definition().name());
    assertEquals(1, created.subscription().revision());
    assertTrue(created.secret().reveal().startsWith("whsec_"));
    assertEquals(created.subscription().id(),
        new WebhookId("sub-1"));
    assertTrue(scenario.store.subscription(WORKSPACE, created.subscription()
        .id()).isPresent());
    assertEquals(1, scenario.store.receiptCount());
  }

  @Test
  void storesTheSecretNameAsTheSubscriptionReference() {
    CreateWebhook.Created created = useCase(false)
        .execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely();

    assertEquals("process-platform/test/w-1/sub-1",
        created.subscription().secretRef());
    assertEquals(created.secret().reveal(),
        scenario.store.secret(WORKSPACE, created.subscription().id())
            .orElseThrow().reveal());
  }

  @Test
  void replayWithTheSameKeyReturnsTheSubscriptionWithoutSecret() {
    CreateWebhook create = useCase(false);
    CreateWebhook.Created first = create
        .execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely();

    CreateWebhook.Created replay = create
        .execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely();

    assertNull(replay.secret());
    assertEquals(first.subscription().id(), replay.subscription().id());
    assertEquals(1, scenario.store.secretCount());
  }

  @Test
  void reusedKeyWithAnotherBodyIsRefused() {
    CreateWebhook create = useCase(false);
    create.execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely();

    var pending = create.execute(command("Outro", HTTPS_URL, true, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void replayFailsWhenTheSubscriptionNoLongerExists() {
    CreateWebhook create = useCase(false);
    CreateWebhook.Created first = create
        .execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely();
    scenario.store.remove(first.subscription(), IdempotencyReceipt.of(
        WORKSPACE, ACTOR, new IdempotencyKey("other"), "x", "x", CLOCK
            .instant()))
        .await().indefinitely();

    var pending = create.execute(command("Financeiro", HTTPS_URL, true, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void enabledDefaultsToTrueWhenOmitted() {
    CreateWebhook.Created created = useCase(false)
        .execute(command("Financeiro", HTTPS_URL, null, KEY))
        .await().indefinitely();

    assertTrue(created.subscription().definition().enabled());
  }

  @Test
  void refusesWithoutManagePermission() {
    Scenario withoutPermission = new Scenario(EnumSet.noneOf(
        IntegrationPermission.class));
    CreateWebhook create = new CreateWebhook(withoutPermission.grants(),
        withoutPermission.store, withoutPermission.store,
        withoutPermission.store, CLOCK, false,
        new CreateWebhook.Generators(withoutPermission.ids(),
            withoutPermission.secrets()));

    var pending = create.execute(command("Financeiro", HTTPS_URL, true, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }

  @Test
  void refusesAnInvalidDefinitionBeforeTouchingTheVault() {
    var pending = useCase(false).execute(command(" ", HTTPS_URL, true, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.WEBHOOK_INVALID, error.code());
    assertEquals(0, scenario.store.secretCount());
  }

  @Test
  void refusesAPlainHttpDestinationOutsideTheLocalStage() {
    var pending = useCase(false).execute(command("Financeiro",
        "http://hooks.example.com/in", true, KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.INVALID_DESTINATION, error.code());
  }

  @Test
  void acceptsPlainHttpWhenTheLocalStageAllowsIt() {
    CreateWebhook.Created created = useCase(true)
        .execute(command("Local", "http://hooks.example.com/in", true, KEY))
        .await().indefinitely();

    assertEquals("Local", created.subscription().definition().name());
  }

  @Test
  void rollsBackTheSecretWhenTheSubscriptionIsNotSaved() {
    scenario.store.failAdd();

    var pending = useCase(false).execute(command("Financeiro", HTTPS_URL, true,
        KEY));
    assertThrows(IllegalStateException.class, () -> awaitResult(pending));

    assertEquals(0, scenario.store.secretCount());
  }

  @Test
  void refusesWhenTheWorkspaceReachedTheLimit() {
    scenario.store.limitTo(1);
    CreateWebhook create = useCase(false);
    create.execute(command("Primeira", HTTPS_URL, true, KEY))
        .await().indefinitely();

    var pending = create.execute(command("Segunda", HTTPS_URL, true,
        new IdempotencyKey("key-2")));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.WEBHOOK_LIMIT_REACHED, error.code());
    assertEquals(1, scenario.store.secretCount());
  }

  @Test
  void stopsWhenTheSecretCannotBeStored() {
    scenario.store.failSecretStore();

    var pending = useCase(false).execute(command("Financeiro", HTTPS_URL, true,
        KEY));
    assertThrows(IllegalStateException.class, () -> awaitResult(pending));

    assertFalse(scenario.store.subscription(WORKSPACE, new WebhookId("sub-1"))
        .isPresent());
  }

  @Test
  void theSubscriptionKeepsTheActorAsCreator() {
    WebhookSubscription subscription = useCase(false)
        .execute(command("Financeiro", HTTPS_URL, true, KEY))
        .await().indefinitely().subscription();

    assertEquals(ACTOR, subscription.createdBy());
    assertNotNull(subscription.createdAt());
  }

}
