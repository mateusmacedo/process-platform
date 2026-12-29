package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.smallrye.mutiny.Uni;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;

class RemoveInboundIntegrationTest {

  private static final IntegrationId ID = new IntegrationId("int-1");

  private final Scenario scenario = new Scenario();
  private final InMemoryInboundIntegrations store = new InMemoryInboundIntegrations();
  private final InMemoryMachineClients clients = new InMemoryMachineClients();

  private RemoveInboundIntegration useCase(Scenario from) {
    return new RemoveInboundIntegration(from.grants(), store, store, clients,
        CLOCK);
  }

  private RemoveInboundIntegration.Command command(IdempotencyKey key,
      long revision) {
    return new RemoveInboundIntegration.Command(WORKSPACE, ID, key, revision);
  }

  private void seedWithClient() {
    String clientId = clients.create("Financeiro", "ingest-scope")
        .await().indefinitely().clientId();
    InboundDefinition definition = InboundDefinition.of("Financeiro",
        InboundKind.SIGNAL_RUN, null, null, true);
    store.seed(InboundIntegration.create(ID, WORKSPACE, definition, clientId,
        ACTOR, CLOCK.instant()));
  }

  @Test
  void revokesTheClientAndTheIntegration() {
    seedWithClient();

    useCase(scenario).execute(command(KEY, 1)).await().indefinitely();

    assertNull(store.stored(ID));
    assertFalse(clients.contains("client-1"));
    assertEquals(1, store.receiptCount());
  }

  @Test
  void aRepeatedKeyAfterSuccessDoesNothingMore() {
    seedWithClient();
    useCase(scenario).execute(command(KEY, 1)).await().indefinitely();

    useCase(scenario).execute(command(KEY, 1)).await().indefinitely();

    assertNull(store.stored(ID));
  }

  @Test
  void aRetryAfterAFailedDeleteFinishesTheRevocation() {
    seedWithClient();
    clients.failDelete();

    Uni<?> pending = useCase(scenario).execute(command(KEY, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));
    assertEquals(IntegrationError.Code.IDENTITY_PROVIDER_UNAVAILABLE,
        error.code());
    assertTrue(store.stored(ID).removalPending());

    clients.stopFailing();
    useCase(scenario).execute(command(KEY, 1)).await().indefinitely();

    assertNull(store.stored(ID));
    assertFalse(clients.contains("client-1"));
  }

  @Test
  void aStaleRevisionIsRejectedBeforeAnyChange() {
    seedWithClient();

    Uni<?> pending = useCase(scenario).execute(command(KEY, 7));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
    assertFalse(store.stored(ID).removalPending());
    assertTrue(clients.contains("client-1"));
  }

  @Test
  void anIntegrationThatWasAlreadyRemovedIsNotFound() {
    Uni<?> pending = useCase(scenario).execute(command(KEY, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void aRepeatedKeyWithAnotherRequestIsRejected() {
    seedWithClient();
    useCase(scenario).execute(command(KEY, 1)).await().indefinitely();

    Uni<?> pending = useCase(scenario)
        .execute(new RemoveInboundIntegration.Command(WORKSPACE,
            new IntegrationId("int-2"), KEY, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void aPersonWithoutPermissionRevokesNothing() {
    seedWithClient();
    Scenario withoutPermission = new Scenario(
        EnumSet.noneOf(IntegrationPermission.class));

    Uni<?> pending = useCase(withoutPermission).execute(command(KEY, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertFalse(store.stored(ID).removalPending());
    assertTrue(clients.contains("client-1"));
  }
}
