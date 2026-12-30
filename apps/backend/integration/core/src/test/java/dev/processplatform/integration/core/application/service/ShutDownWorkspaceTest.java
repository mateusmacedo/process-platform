package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import io.smallrye.mutiny.Uni;

class ShutDownWorkspaceTest {

  private static final WorkspaceId OTHER = new WorkspaceId("w-2");
  private static final PersonId DELETER = new PersonId("p-9");

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final InMemoryInboundIntegrations integrations = new InMemoryInboundIntegrations();
  private final InMemoryMachineClients clients = new InMemoryMachineClients();
  private final Scenario scenario = new Scenario();

  @BeforeEach
  void refuseWritesAfterTheMark() {
    integrations.refuseWritesWhen(
        workspace -> closures.stored(workspace) != null);
    scenario.store.refuseWritesWhen(
        workspace -> closures.stored(workspace) != null);
  }

  private ShutDownWorkspace shutDown(MachineClients machineClients) {
    return new ShutDownWorkspace(closures, integrations, machineClients,
        scenario.store, CLOCK);
  }

  private ShutDownWorkspace.Report execute(MachineClients machineClients) {
    return shutDown(machineClients).execute(closure()).await().indefinitely();
  }

  private static WorkspaceClosure closure() {
    return new WorkspaceClosure(WORKSPACE, DELETER, "evt-1", NOW);
  }

  private InboundIntegration seedIntegration(String id, WorkspaceId workspace,
      boolean enabled) {
    MachineClient client = clients.create(id, "scope").await().indefinitely();
    InboundIntegration integration = InboundIntegration.create(
        new IntegrationId(id), workspace,
        InboundDefinition.of("Formulário " + id, InboundKind.CREATE_CARD,
            "board-1", "column-1", enabled),
        client.clientId(), Scenario.ACTOR, NOW);
    integrations.seed(integration);
    return integration;
  }

  private void seedSubscription(String id, WorkspaceId workspace) {
    scenario.store.seed(new WebhookSubscription(new WebhookId(id), workspace,
        Scenario.definition(), "process-platform/test/" + id, 1, false,
        Scenario.ACTOR, Scenario.ACTOR, NOW, NOW));
  }

  private InboundIntegration storedIntegration(String id) {
    return integrations.stored(new IntegrationId(id));
  }

  private WebhookSubscription storedSubscription(String id,
      WorkspaceId workspace) {
    return scenario.store.subscription(workspace, new WebhookId(id))
        .orElseThrow();
  }

  @Test
  void disablesWhatTheWorkspaceReceivesAndSendsAndErasesTheCredentials() {
    InboundIntegration enabled = seedIntegration("int-1", WORKSPACE, true);
    seedSubscription("sub-1", WORKSPACE);

    ShutDownWorkspace.Report report = execute(clients);

    assertEquals(new ShutDownWorkspace.Report(1, 1, 1), report);
    assertFalse(clients.contains(enabled.clientId()));
    assertFalse(storedIntegration("int-1").definition().enabled());
    assertEquals(DELETER, storedIntegration("int-1").updatedBy());
    assertNotNull(storedIntegration("int-1").credentialErasedAt());
    assertFalse(storedSubscription("sub-1", WORKSPACE).definition().enabled());
    assertEquals(DELETER,
        storedSubscription("sub-1", WORKSPACE).updatedBy());
    assertEquals("evt-1", closures.stored(WORKSPACE).eventId());
  }

  @Test
  void erasesTheCredentialOfAnAlreadyDisabledIntegration() {
    InboundIntegration disabled = seedIntegration("int-1", WORKSPACE, false);

    ShutDownWorkspace.Report report = execute(clients);

    assertEquals(new ShutDownWorkspace.Report(1, 0, 0), report);
    assertFalse(clients.contains(disabled.clientId()));
  }

  @Test
  void onlyRecordsTheErasedCredentialOfAnIntegrationMarkedForRemoval() {
    InboundIntegration marked = seedIntegration("int-1", WORKSPACE, true)
        .markedForRemoval();
    integrations.seed(marked);

    ShutDownWorkspace.Report report = execute(clients);

    assertEquals(new ShutDownWorkspace.Report(1, 0, 0), report);
    assertFalse(clients.contains(marked.clientId()));
    assertTrue(storedIntegration("int-1").definition().enabled());
    assertNotNull(storedIntegration("int-1").credentialErasedAt());
  }

  @Test
  void changesNothingWhenTheSameDeletionArrivesAgain() {
    seedIntegration("int-1", WORKSPACE, true);
    seedSubscription("sub-1", WORKSPACE);
    execute(clients);
    InboundIntegration integration = storedIntegration("int-1");
    WebhookSubscription subscription = storedSubscription("sub-1", WORKSPACE);

    ShutDownWorkspace.Report repeated = execute(clients);

    assertEquals(new ShutDownWorkspace.Report(0, 0, 0), repeated);
    assertEquals(integration, storedIntegration("int-1"));
    assertEquals(subscription, storedSubscription("sub-1", WORKSPACE));
  }

  @Test
  void continuesFromWhereItStoppedAfterAFailureInTheMiddle() {
    seedIntegration("int-1", WORKSPACE, true);
    seedIntegration("int-2", WORKSPACE, true);
    seedSubscription("sub-1", WORKSPACE);

    MachineClients failing = failingAfterOneDeletion();

    assertThrows(IntegrationError.class, () -> execute(failing));

    assertEquals("evt-1", closures.stored(WORKSPACE).eventId());

    ShutDownWorkspace.Report resumed = execute(clients);

    assertEquals(1, resumed.erased());
    assertEquals(0, clients.size());
    assertFalse(storedIntegration("int-1").definition().enabled());
    assertFalse(storedIntegration("int-2").definition().enabled());
    assertFalse(storedSubscription("sub-1", WORKSPACE).definition().enabled());
  }

  @Test
  void leavesTheItemsOfAnotherWorkspaceAlone() {
    seedIntegration("int-1", WORKSPACE, true);
    InboundIntegration other = seedIntegration("int-2", OTHER, true);
    seedSubscription("sub-1", WORKSPACE);
    seedSubscription("sub-2", OTHER);
    WebhookSubscription otherSubscription = storedSubscription("sub-2", OTHER);

    execute(clients);

    assertFalse(storedIntegration("int-1").definition().enabled());
    assertFalse(storedSubscription("sub-1", WORKSPACE).definition().enabled());
    assertEquals(other, storedIntegration("int-2"));
    assertTrue(clients.contains(other.clientId()));
    assertNull(closures.stored(OTHER));
    assertEquals(otherSubscription, storedSubscription("sub-2", OTHER));
  }

  private MachineClients failingAfterOneDeletion() {
    return new MachineClients() {
      private int deletions;

      @Override
      public Uni<MachineClient> create(String name, String scope) {
        return clients.create(name, scope);
      }

      @Override
      public Uni<Void> delete(String clientId) {
        if (deletions++ > 0) {
          clients.failDelete();
        }
        Uni<Void> deleted = clients.delete(clientId);
        clients.stopFailing();
        return deleted;
      }
    };
  }

  /**
   * WHY: a gravação que venceu a marca por um instante só é achada se o
   * encerramento marca antes e lista depois.
   */
  @Test
  void shutsDownWhatWasWrittenJustBeforeTheMark() {
    WorkspaceClosures writingFirst = new WorkspaceClosures() {
      @Override
      public Uni<Void> markClosed(WorkspaceClosure closure) {
        seedIntegration("int-late", WORKSPACE, true);
        seedSubscription("sub-late", WORKSPACE);
        return closures.markClosed(closure);
      }

      @Override
      public Uni<Boolean> isClosed(WorkspaceId workspace) {
        return closures.isClosed(workspace);
      }
    };

    new ShutDownWorkspace(writingFirst, integrations, clients, scenario.store,
        CLOCK).execute(closure()).await().indefinitely();

    assertFalse(storedIntegration("int-late").definition().enabled());
    assertFalse(
        storedSubscription("sub-late", WORKSPACE).definition().enabled());
    assertEquals(0, clients.size());
  }
}
