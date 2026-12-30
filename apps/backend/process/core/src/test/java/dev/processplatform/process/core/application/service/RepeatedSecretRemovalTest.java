package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionChanges;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.DestinationPolicy;

/**
 * A repetição da remoção e da troca que tira o segredo. O segredo que sobra no
 * cofre depois da primeira resposta faz o papel da falha em tirá-lo.
 */
class RepeatedSecretRemovalTest {

  private static final String API = "https://api.example.com";
  private static final String TOKEN = "Bearer s3cr3t";
  private static final String NEW_TOKEN = "Bearer outro";

  private final Scenario scenario = new Scenario();
  private final AtomicInteger ids = new AtomicInteger();

  @Test
  void removesTheSecretAgainWhenTheRemovalIsRepeated() {
    Connection created = authenticated();
    RemoveConnection.Command command = new RemoveConnection.Command(WS,
        created.id(), created.revision(), Scenario.key("k-remove", "hash"));
    await(remove().execute(command));
    leaveASecret(created);

    await(remove().execute(command));

    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void removesTheSecretAgainWhenTheChangeThatDroppedItIsRepeated() {
    Connection created = authenticated();
    ChangeConnection.Command command = dropSecret(created);
    Connection first = await(change().execute(command));
    leaveASecret(created);

    Connection repeated = await(change().execute(command));

    assertEquals(first, repeated);
    assertEquals(0, scenario.secrets.size());
  }

  @Test
  void keepsTheSecretTheConnectionGainedAfterTheDrop() {
    Connection created = authenticated();
    ChangeConnection.Command command = dropSecret(created);
    Connection dropped = await(change().execute(command));
    await(change().execute(new ChangeConnection.Command(WS, created.id(), null,
        new ConnectionChanges(null, null, null, null, "Authorization", null,
            null, ConnectionSecret.of(NEW_TOKEN), false),
        dropped.revision(), Scenario.key())));

    await(change().execute(command));

    assertEquals(Optional.of(NEW_TOKEN),
        scenario.secrets.valueOf(WS, created.id()));
  }

  @Test
  void removesTheSecretAgainWhenTheConnectionIsGone() {
    Connection created = authenticated();
    ChangeConnection.Command command = dropSecret(created);
    Connection dropped = await(change().execute(command));
    await(remove().execute(new RemoveConnection.Command(WS, created.id(),
        dropped.revision(), Scenario.key())));
    leaveASecret(created);

    await(change().execute(command));

    assertEquals(0, scenario.secrets.size());
  }

  /**
   * WHY: o segredo é guardado antes de a conexão dizer que o tem; o renomear
   * repetido nesse intervalo não pode apagar o que outra pessoa está gravando.
   */
  @Test
  void keepsTheSecretBeingStoredWhenAChangeThatDoesNotDropItIsRepeated() {
    Connection dropped = await(
        change().execute(dropSecret(authenticated())));
    ChangeConnection.Command rename = new ChangeConnection.Command(WS,
        dropped.id(), null, new ConnectionChanges("Faturas", null, null, null,
            null, null, null, null, false),
        dropped.revision(), Scenario.key("k-rename", "hash"));
    Connection renamed = await(change().execute(rename));
    leaveASecret(renamed);

    Connection repeated = await(change().execute(rename));

    assertEquals(renamed, repeated);
    assertEquals(Optional.of(TOKEN),
        scenario.secrets.valueOf(WS, dropped.id()));
  }

  private Connection authenticated() {
    return await(new CreateConnection(scenario.grants, scenario.connections,
        scenario.secrets, CLOCK,
        () -> new ConnectionId("c-" + ids.incrementAndGet()),
        DestinationPolicy.STRICT, scenario.receipts)
        .execute(new CreateConnection.Command(WS, "Pedidos", "http", API, null,
            null, "Authorization", null, null, ConnectionSecret.of(TOKEN),
            Scenario.key())));
  }

  private ChangeConnection change() {
    return new ChangeConnection(scenario.grants, scenario.connections,
        scenario.secrets, CLOCK, DestinationPolicy.STRICT, scenario.receipts);
  }

  private RemoveConnection remove() {
    return new RemoveConnection(scenario.grants, scenario.connections,
        scenario.secrets, scenario.receipts);
  }

  private static ChangeConnection.Command dropSecret(Connection read) {
    return new ChangeConnection.Command(WS, read.id(), null,
        new ConnectionChanges(null, null, null, null, "", null, null, null,
            true),
        read.revision(), Scenario.key("k-drop", "hash"));
  }

  private void leaveASecret(Connection connection) {
    await(scenario.secrets.store(WS, connection.id(),
        ConnectionSecret.of(TOKEN)));
  }
}
