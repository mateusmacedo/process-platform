package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;

class CreateInboundIntegrationTest {

  private final Scenario scenario = new Scenario();
  private final InMemoryInboundIntegrations store = new InMemoryInboundIntegrations();
  private final InMemoryMachineClients clients = new InMemoryMachineClients();
  private int nextId = 1;

  private CreateInboundIntegration useCase(Scenario from) {
    return new CreateInboundIntegration(from.grants(), store, store,
        new CreateInboundIntegration.ClientProvisioning(clients,
            "ingest-scope"),
        CLOCK, () -> new IntegrationId("int-" + nextId++));
  }

  private static CreateInboundIntegration.Command cardCommand(
      IdempotencyKey key) {
    return new CreateInboundIntegration.Command(WORKSPACE, key, "Financeiro",
        InboundKind.CREATE_CARD, "board-1", "lane-1", true);
  }

  @Test
  void createsTheIntegrationAndReturnsTheSecretOnce() {
    CreateInboundIntegration.Created created = useCase(scenario)
        .execute(cardCommand(KEY)).await().indefinitely();

    assertEquals("secret-client-1", created.clientSecret());
    assertEquals("client-1", created.integration().clientId());
    assertEquals("ingest-scope", clients.lastScope());
    assertTrue(clients.contains("client-1"));
    assertNotNull(store.stored(new IntegrationId("int-1")));
  }

  @Test
  void aRepeatedKeyReturnsTheIntegrationWithoutTheSecret() {
    useCase(scenario).execute(cardCommand(KEY)).await().indefinitely();

    CreateInboundIntegration.Created repeated = useCase(scenario)
        .execute(cardCommand(KEY)).await().indefinitely();

    assertNull(repeated.clientSecret());
    assertEquals("client-1", repeated.integration().clientId());
    assertEquals(1, clients.size());
  }

  @Test
  void aRepeatedKeyWithAnotherRequestIsRejected() {
    useCase(scenario).execute(cardCommand(KEY)).await().indefinitely();
    CreateInboundIntegration.Command other = new CreateInboundIntegration.Command(
        WORKSPACE, KEY, "Outro", InboundKind.CREATE_CARD, "board-1", "lane-1",
        true);

    var pending = useCase(scenario).execute(other);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void aRepeatedKeyWhoseIntegrationWasRemovedIsNotFound() {
    useCase(scenario).execute(cardCommand(KEY)).await().indefinitely();
    store.forget(new IntegrationId("int-1"));

    var pending = useCase(scenario).execute(cardCommand(KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void aPersonWithoutPermissionCreatesNothing() {
    Scenario withoutPermission = new Scenario(
        EnumSet.noneOf(IntegrationPermission.class));

    var pending = useCase(withoutPermission).execute(cardCommand(KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertFalse(clients.contains("client-1"));
    assertEquals(0, store.receiptCount());
  }

  @Test
  void aFullWorkspaceCreatesNoClient() {
    IntStream.range(0, InboundIntegration.MAX_PER_WORKSPACE).forEach(index -> {
      InboundDefinition definition = InboundDefinition.of("Antigo",
          InboundKind.SIGNAL_RUN, null, null, true);
      store.seed(InboundIntegration.create(new IntegrationId("old-" + index),
          WORKSPACE, definition, "old-client-" + index, ACTOR,
          CLOCK.instant()));
    });

    var pending = useCase(scenario).execute(cardCommand(KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.INBOUND_INTEGRATION_LIMIT_REACHED,
        error.code());
    assertEquals(0, clients.size());
  }

  @Test
  void aRefusedDefinitionCreatesNoClient() {
    CreateInboundIntegration.Command blankName = new CreateInboundIntegration.Command(
        WORKSPACE, KEY, " ", InboundKind.CREATE_CARD, "board-1", "lane-1",
        true);

    var pending = useCase(scenario).execute(blankName);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.INBOUND_INTEGRATION_INVALID,
        error.code());
    assertEquals(0, clients.size());
  }

  @Test
  void aFailedWriteDeletesTheClientItCreated() {
    store.failAdd();

    var pending = useCase(scenario).execute(cardCommand(KEY));
    assertThrows(IllegalStateException.class, () -> awaitResult(pending));

    assertFalse(clients.contains("client-1"));
  }

  @Test
  void aFailedDeleteKeepsTheOriginalError() {
    store.failAdd();
    clients.failDelete();

    var pending = useCase(scenario).execute(cardCommand(KEY));
    IllegalStateException error = assertThrows(IllegalStateException.class,
        () -> awaitResult(pending));

    assertEquals("falha ao gravar", error.getMessage());
    assertEquals(1, error.getSuppressed().length);
  }

  @Test
  void aWriteRefusedByTheDeletedWorkspaceDeletesTheClient() {
    store.refuseWritesWhen(WORKSPACE::equals);

    var pending = useCase(scenario).execute(cardCommand(KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.WORKSPACE_DELETED, error.code());
    assertEquals(0, clients.size());
    assertEquals(0, store.receiptCount());
  }

  @Test
  void aClientThatCannotBeDeletedIsHandedOverById() {
    List<String> left = new ArrayList<>();
    List<Throwable> causes = new ArrayList<>();
    store.refuseWritesWhen(WORKSPACE::equals);
    clients.failDelete();
    CreateInboundIntegration creating = new CreateInboundIntegration(
        scenario.grants(), store, store,
        new CreateInboundIntegration.ClientProvisioning(clients, "ingest-scope",
            (workspace, clientId, cause) -> {
              left.add(workspace.value() + " " + clientId);
              causes.add(cause);
            }),
        CLOCK, () -> new IntegrationId("int-1"));

    var pending = creating.execute(cardCommand(KEY));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.WORKSPACE_DELETED, error.code());
    assertEquals(List.of(WORKSPACE.value() + " client-1"), left);
    assertEquals(List.of(error.getSuppressed()), causes);
  }
}
