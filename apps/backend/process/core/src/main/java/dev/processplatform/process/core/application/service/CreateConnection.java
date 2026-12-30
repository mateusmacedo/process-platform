package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.ConnectionSettings;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.DestinationPolicy;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.RecipientDomains;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Cria a conexão do workspace (ADR 0044), dentro da política de destinos. O
 * segredo, quando vem, vai para o cofre antes da conexão, para a conexão nunca
 * dizer que tem um segredo que ainda não existe.
 */
public final class CreateConnection {

  /**
   * NOTE: {@code capacity} e {@code ratePerMinute} nulos valem os padrões;
   * {@code secret}, os cabeçalhos e os domínios de destinatário nulos faltam.
   */
  public record Command(WorkspaceId workspace, String name, String type,
      String destination, Integer capacity, String idempotencyHeader,
      String authHeader, Integer ratePerMinute,
      List<String> allowedRecipientDomains, ConnectionSecret secret,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Connections connections;
  private final ConnectionSecrets secrets;
  private final Clock clock;
  private final Supplier<ConnectionId> newId;
  private final DestinationPolicy destinations;

  public CreateConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets, Clock clock, Supplier<ConnectionId> newId,
      DestinationPolicy destinations,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.newId = Objects.requireNonNull(newId, "newId");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Connection> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom()
                .item(stored.result(Connection.class)),
                context -> create(command, context)));
  }

  private Uni<Connection> create(Command command, CommandContext context) {
    Connection created = Connection.create(newId.get(), command.workspace(),
        settingsOf(command), command.secret() != null, clock.instant());
    destinations.require(created);
    return save(created, command.secret(), context);
  }

  private Uni<Connection> save(Connection created, ConnectionSecret secret,
      CommandContext context) {
    if (secret == null) {
      return connections.add(created, context).replaceWith(created);
    }
    return secrets.store(created.workspace(), created.id(), secret)
        .flatMap(stored -> connections.add(created, context)
            .onFailure(ProcessError.class)
            .recoverWithUni(refused -> SecretRollback.failAfterRemoving(
                secrets, created.workspace(), created.id(), refused)))
        .replaceWith(created);
  }

  private static ConnectionSettings settingsOf(Command command) {
    ConnectionType type = ConnectionType.of(command.type())
        .orElseThrow(() -> ProcessError
            .invalidInput("O tipo da conexão é http ou email."));
    int capacity = command.capacity() == null
        ? ConnectionSettings.DEFAULT_CAPACITY
        : command.capacity();
    int ratePerMinute = command.ratePerMinute() == null
        ? ConnectionSettings.DEFAULT_RATE_PER_MINUTE
        : command.ratePerMinute();
    return new ConnectionSettings(command.name(), type, command.destination(),
        capacity, command.idempotencyHeader(), command.authHeader(),
        ratePerMinute, RecipientDomains.of(command.allowedRecipientDomains()));
  }
}
