package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.NOW;
import static dev.processplatform.process.core.application.service.Scenario.OTHER;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.assertFails;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionChanges;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.DestinationPolicy;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

class ConnectionsTest {

  private static final String API = "https://api.example.com";
  private static final String TOKEN = "Bearer s3cr3t";

  private final Scenario scenario = new Scenario();
  private final AtomicInteger ids = new AtomicInteger();

  private CreateConnection create() {
    return new CreateConnection(scenario.grants, scenario.connections,
        scenario.secrets, CLOCK,
        () -> new ConnectionId("c-" + ids.incrementAndGet()),
        DestinationPolicy.STRICT, scenario.receipts);
  }

  private ChangeConnection change() {
    return new ChangeConnection(scenario.grants, scenario.connections,
        scenario.secrets, CLOCK, DestinationPolicy.STRICT, scenario.receipts);
  }

  private RemoveConnection remove() {
    return new RemoveConnection(scenario.grants, scenario.connections,
        scenario.secrets, scenario.receipts);
  }

  private Connection http(String name) {
    return await(create().execute(new CreateConnection.Command(WS, name,
        "http", API, null, null, null, null, null, null, Scenario.key())));
  }

  private Connection authenticated(String name) {
    return await(create().execute(new CreateConnection.Command(WS, name,
        "http", API, 3, "Idempotency-Key", "Authorization", null, null,
        ConnectionSecret.of(TOKEN), Scenario.key())));
  }

  private static ConnectionChanges rename(String name) {
    return new ConnectionChanges(name, null, null, null, null, null, null, null,
        false);
  }

  private static Grants machine(Set<ProcessPermission> permissions) {
    return workspace -> Uni.createFrom().item(new WorkspaceGrants(workspace,
        new PersonId("run-client"), permissions));
  }

  @Test
  void createsAConnectionWithTheDefaultCapacityAndNoSecret() {
    Connection created = http("Pedidos");

    assertEquals(new ConnectionId("c-1"), created.id());
    assertEquals(5, created.settings().capacity());
    assertEquals(NOW, created.createdAt());
    assertFalse(created.secretConfigured());
    assertEquals(created, scenario.connections.get(WS, created.id()));
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void keepsTheSecretInTheVaultAndOnlySaysItIsConfigured() {
    Connection created = authenticated("Pedidos");

    assertTrue(created.secretConfigured());
    assertEquals(Optional.of(TOKEN),
        scenario.secrets.valueOf(WS, created.id()));
    assertFalse(created.toString().contains(TOKEN));
  }

  @Test
  void createsAnEmailConnection() {
    Connection created = await(create().execute(new CreateConnection.Command(
        WS, "Avisos", "email", "avisos@example.com", 2, null, null, null, null,
        null, Scenario.key())));

    assertEquals("avisos@example.com", created.settings().destination());
  }

  @Test
  void refusesAnUnknownType() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        failureOf(create().execute(new CreateConnection.Command(WS, "Fila",
            "sqs", API, null, null, null, null, null, null, Scenario.key()))));
  }

  @Test
  void refusesANameAnotherConnectionHasAndTakesTheSecretBack() {
    http("Pedidos");

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN,
        failureOf(create().execute(new CreateConnection.Command(WS,
            " pedidos ", "http", API, null, null, "Authorization", null, null,
            ConnectionSecret.of(TOKEN), Scenario.key()))));
    assertEquals(1, scenario.connections.size());
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void answersTheSavingFailureEvenWhenTheVaultAlsoFails() {
    http("Pedidos");
    RuntimeException vaultDown = new IllegalStateException("cofre fora");
    scenario.secrets.failNextRemove(vaultDown);

    ProcessError refused = assertFails(create()
        .execute(new CreateConnection.Command(WS, "Pedidos", "http", API, null,
            null, "Authorization", null, null, ConnectionSecret.of(TOKEN),
            Scenario.key())));

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN, refused.code());
    assertSame(vaultDown, refused.getSuppressed()[0]);
  }

  @Test
  void doesNotCreateTheConnectionWhenTheVaultFails() {
    scenario.secrets.failNextStore(new IllegalStateException("cofre fora"));
    Uni<Connection> creating = create().execute(new CreateConnection.Command(
        WS, "Pedidos", "http", API, null, null, "Authorization", null, null,
        ConnectionSecret.of(TOKEN), Scenario.key()));

    assertThrows(IllegalStateException.class, () -> await(creating));
    assertEquals(0, scenario.connections.size());
  }

  @Test
  void listsTheConnectionsOfTheWorkspaceByName() {
    http("Pedidos");
    http("Clientes");
    scenario.grants.allowAll(OTHER);
    await(create().execute(new CreateConnection.Command(OTHER, "Alheia",
        "http", API, null, null, null, null, null, null, Scenario.key())));

    List<Connection> listed = await(new ListConnections(scenario.grants,
        scenario.connections).execute(new ListConnections.Command(WS)));

    assertEquals(List.of("Clientes", "Pedidos"),
        listed.stream().map(Connection::name).toList());
  }

  @Test
  void showsAConnectionToWhoManagesTheWorkspace() {
    Connection created = http("Pedidos");

    Connection viewed = await(new ViewConnection(scenario.grants,
        scenario.connections)
        .execute(new ViewConnection.Command(WS, created.id())));

    assertEquals(created, viewed);
  }

  @Test
  void showsAConnectionToTheMachineClientWithTheReadingScope() {
    Connection created = http("Pedidos");

    Connection viewed = await(new ViewConnection(
        machine(Set.of(ProcessPermission.READ)), scenario.connections)
        .execute(new ViewConnection.Command(WS, created.id())));

    assertEquals(created, viewed);
  }

  @Test
  void refusesTheMachineClientWithoutTheReadingScope() {
    Connection created = http("Pedidos");

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(new ViewConnection(machine(Set.of()), scenario.connections)
            .execute(new ViewConnection.Command(WS, created.id()))));
  }

  @Test
  void showsAndListsTheConnectionsToWhoDrawsProcesses() {
    Connection created = http("Pedidos");
    scenario.grants.allow(WS, ProcessPermission.READ);

    assertEquals(created, await(new ViewConnection(scenario.grants,
        scenario.connections)
        .execute(new ViewConnection.Command(WS, created.id()))));
    assertEquals(List.of(created), await(new ListConnections(
        scenario.grants, scenario.connections)
        .execute(new ListConnections.Command(WS))));
  }

  @Test
  void refusesTheConnectionsToWhoNeitherReadsProcessesNorManages() {
    Connection created = http("Pedidos");
    scenario.grants.allow(WS, ProcessPermission.CREATE);

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(new ViewConnection(scenario.grants, scenario.connections)
            .execute(new ViewConnection.Command(WS, created.id()))));
    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(new ListConnections(scenario.grants, scenario.connections)
            .execute(new ListConnections.Command(WS))));
  }

  @Test
  void answersNotFoundForAConnectionOfAnotherWorkspace() {
    Connection created = http("Pedidos");
    scenario.grants.allowAll(OTHER);

    assertEquals(ProcessError.Code.CONNECTION_NOT_FOUND,
        failureOf(new ViewConnection(scenario.grants, scenario.connections)
            .execute(new ViewConnection.Command(OTHER, created.id()))));
  }

  @Test
  void refusesEveryChangeWithoutTheManagePermission() {
    Connection created = http("Pedidos");
    scenario.grants.allow(WS, ProcessPermission.READ,
        ProcessPermission.CREATE, ProcessPermission.UPDATE,
        ProcessPermission.PUBLISH);

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(create().execute(new CreateConnection.Command(WS, "Outra",
            "http", API, null, null, null, null, null, null, Scenario.key()))));
    assertEquals(ProcessError.Code.FORBIDDEN, failureOf(change().execute(
        new ChangeConnection.Command(WS, created.id(), null, rename("X"),
            created.revision(), Scenario.key()))));
    assertEquals(ProcessError.Code.FORBIDDEN, failureOf(remove()
        .execute(new RemoveConnection.Command(WS, created.id(),
            created.revision(), Scenario.key()))));
  }

  @Test
  void changesTheConnectionInTheNextRevision() {
    Connection created = http("Pedidos");

    Connection changed = await(change().execute(new ChangeConnection.Command(
        WS, created.id(), "http", rename("Pedidos novos"),
        created.revision(), Scenario.key())));

    assertEquals("Pedidos novos", changed.name());
    assertEquals(2, changed.revision());
    assertEquals(changed, scenario.connections.get(WS, created.id()));
  }

  @Test
  void answersTheSameConnectionWhenTheChangeKeepsEverything() {
    Connection created = http("Pedidos");

    Connection unchanged = await(change().execute(
        new ChangeConnection.Command(WS, created.id(), null,
            rename("Pedidos"), created.revision(), Scenario.key())));

    assertEquals(created, unchanged);
  }

  @Test
  void refusesChangingTheType() {
    Connection created = http("Pedidos");

    assertEquals(ProcessError.Code.INVALID_INPUT, failureOf(change().execute(
        new ChangeConnection.Command(WS, created.id(), "email",
            rename("Pedidos"), created.revision(), Scenario.key()))));
  }

  @Test
  void refusesANameAnotherConnectionHasOnChange() {
    http("Pedidos");
    Connection other = http("Clientes");

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN,
        failureOf(change().execute(new ChangeConnection.Command(WS,
            other.id(), null, rename("PEDIDOS"), other.revision(),
            Scenario.key()))));
  }

  @Test
  void addsASecretToAConnectionThatHadNone() {
    Connection created = http("Pedidos");

    Connection changed = await(change().execute(new ChangeConnection.Command(
        WS, created.id(), null, new ConnectionChanges(null, null, null, null,
            "Authorization", null, null, ConnectionSecret.of(TOKEN), false),
        created.revision(), Scenario.key())));

    assertTrue(changed.secretConfigured());
    assertEquals(Optional.of(TOKEN),
        scenario.secrets.valueOf(WS, created.id()));
  }

  @Test
  void replacesTheSecretOfAConnection() {
    Connection created = authenticated("Pedidos");

    await(change().execute(new ChangeConnection.Command(WS, created.id(),
        null, new ConnectionChanges(null, null, null, null, null, null, null,
            ConnectionSecret.of("novo"), false),
        created.revision(), Scenario.key())));

    assertEquals(Optional.of("novo"),
        scenario.secrets.valueOf(WS, created.id()));
  }

  @Test
  void removesTheSecretFromTheVaultAfterTheConnectionDropsIt() {
    Connection created = authenticated("Pedidos");

    Connection changed = await(change().execute(new ChangeConnection.Command(
        WS, created.id(), null, new ConnectionChanges(null, null, null, null,
            "", null, null, null, true),
        created.revision(), Scenario.key())));

    assertFalse(changed.secretConfigured());
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void takesBackANewSecretWhenTheChangeFailsToSave() {
    http("Pedidos");
    Connection other = http("Clientes");

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN,
        failureOf(change().execute(new ChangeConnection.Command(WS,
            other.id(), null, new ConnectionChanges("Pedidos", null, null,
                null, "Authorization", null, null, ConnectionSecret.of(TOKEN),
                false),
            other.revision(), Scenario.key()))));
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void keepsTheSavingFailureWhenTheVaultFailsToTakeTheNewSecretBack() {
    http("Pedidos");
    Connection other = http("Clientes");
    RuntimeException vaultDown = new IllegalStateException("cofre fora");
    scenario.secrets.failNextRemove(vaultDown);

    ProcessError refused = assertFails(
        change().execute(new ChangeConnection.Command(WS, other.id(), null,
            new ConnectionChanges("Pedidos", null, null, null, "Authorization",
                null, null, ConnectionSecret.of(TOKEN), false),
            other.revision(), Scenario.key())));

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN, refused.code());
    assertSame(vaultDown, refused.getSuppressed()[0]);
  }

  @Test
  void keepsTheReplacedSecretWhenTheChangeOfAConnectionWithSecretFails() {
    Connection first = authenticated("Pedidos");
    Connection second = authenticated("Clientes");

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN,
        failureOf(change().execute(new ChangeConnection.Command(WS,
            second.id(), null, new ConnectionChanges("Pedidos", null, null,
                null, null, null, null, ConnectionSecret.of("novo"), false),
            second.revision(), Scenario.key()))));
    assertEquals(Optional.of("novo"),
        scenario.secrets.valueOf(WS, second.id()));
    assertEquals(Optional.of(TOKEN), scenario.secrets.valueOf(WS, first.id()));
  }

  @Test
  void removesTheConnectionAndItsSecret() {
    Connection created = authenticated("Pedidos");

    await(remove().execute(
        new RemoveConnection.Command(WS, created.id(), created.revision(),
            Scenario.key())));

    assertEquals(0, scenario.connections.size());
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void removesAnEmailConnectionWithoutTouchingTheVault() {
    Connection created = await(create().execute(new CreateConnection.Command(
        WS, "Avisos", "email", "avisos@example.com", null, null, null, null,
        null, null, Scenario.key())));
    scenario.secrets.failNextRemove(new IllegalStateException("não chame"));

    await(remove().execute(
        new RemoveConnection.Command(WS, created.id(), created.revision(),
            Scenario.key())));

    assertEquals(0, scenario.connections.size());
  }

  @Test
  void refusesRemovingAConnectionThatAPublishedVersionUses() {
    Connection created = authenticated("Pedidos");
    scenario.connections.markUsed(WS, Set.of(created.id()));

    assertEquals(ProcessError.Code.CONNECTION_IN_USE, failureOf(remove()
        .execute(new RemoveConnection.Command(WS, created.id(),
            created.revision(), Scenario.key()))));
    assertEquals(1, scenario.connections.size());
    assertEquals(1, scenario.secrets.size());
  }

  @Test
  void answersNotFoundWhenRemovingAMissingConnection() {
    assertEquals(ProcessError.Code.CONNECTION_NOT_FOUND, failureOf(remove()
        .execute(
            new RemoveConnection.Command(WS, new ConnectionId("c-9"), 1,
                Scenario.key()))));
  }

  @Test
  void refusesAChangeOverAnOldRevision() {
    Connection created = http("Pedidos");
    await(change().execute(new ChangeConnection.Command(WS, created.id(),
        null, rename("Pedidos novos"), created.revision(), Scenario.key())));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(change().execute(new ChangeConnection.Command(WS,
            created.id(), null, rename("Outro"), created.revision(),
            Scenario.key()))));
  }

  @Test
  void refusesARemovalOverAnOldRevision() {
    Connection created = http("Pedidos");
    await(change().execute(new ChangeConnection.Command(WS, created.id(),
        null, rename("Pedidos novos"), created.revision(), Scenario.key())));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, failureOf(remove()
        .execute(new RemoveConnection.Command(WS, created.id(),
            created.revision(), Scenario.key()))));
    assertEquals(1, scenario.connections.size());
  }

  @Test
  void createsWithTheDefaultRateLimitAndTheGivenRecipientDomains() {
    Connection created = await(create().execute(new CreateConnection.Command(
        WS, "Avisos", "email", "atendimento@example.com", null, null, null,
        null, List.of("Example.com"), null, Scenario.key())));

    assertEquals(60, created.settings().ratePerMinute());
    assertEquals(List.of("example.com"),
        created.settings().allowedRecipientDomains().values());
  }

  @Test
  void refusesToCreateADestinationOutsideTheWebPorts() {
    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        failureOf(create().execute(new CreateConnection.Command(WS,
            "Pedidos", "http", "https://api.example.com:8443", null, null,
            null, null, null, null, Scenario.key()))));
    assertEquals(0, scenario.connections.size());
  }

  @Test
  void refusesToCreateASecretForAPlainHttpDestinationBeforeTheVault() {
    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        failureOf(create().execute(new CreateConnection.Command(WS,
            "Pedidos", "http", "http://api.example.com", null, null,
            "Authorization", null, null, ConnectionSecret.of(TOKEN),
            Scenario.key()))));
    assertEquals(0, scenario.connections.size());
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void createsADestinationOfTheLocalEnvironmentWhenTheLocalPolicyAllows() {
    CreateConnection local = new CreateConnection(scenario.grants,
        scenario.connections, scenario.secrets, CLOCK,
        () -> new ConnectionId("c-local"), DestinationPolicy.LOCAL,
        scenario.receipts);

    Connection created = await(local.execute(new CreateConnection.Command(WS,
        "Simulado", "http", "http://mock-api:8080", null, null,
        "Authorization", null, null, ConnectionSecret.of(TOKEN),
        Scenario.key())));

    assertTrue(created.secretConfigured());
  }

  @Test
  void refusesToMoveTheSecretToAnotherServerWithoutTheSecret() {
    Connection created = authenticated("Pedidos");
    ConnectionChanges moved = new ConnectionChanges(null,
        "https://coletor.example.net", null, null, null, null, null, null,
        false);

    ProcessError refused = assertFails(
        change().execute(new ChangeConnection.Command(WS, created.id(), null,
            moved, created.revision(), Scenario.key())));

    assertEquals(ProcessError.Code.INVALID_INPUT, refused.code());
    assertEquals("secret", refused.fields().get(0).name());
    assertEquals(created, scenario.connections.get(WS, created.id()));
  }

  @Test
  void refusesAChangeThatLeavesTheDestinationOutsideThePolicy() {
    Connection created = http("Pedidos");
    ConnectionChanges moved = new ConnectionChanges(null,
        "https://api.example.com:8443", null, null, null, null, null, null,
        false);

    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        failureOf(change().execute(new ChangeConnection.Command(WS,
            created.id(), null, moved, created.revision(), Scenario.key()))));
    assertEquals(created, scenario.connections.get(WS, created.id()));
  }
}
