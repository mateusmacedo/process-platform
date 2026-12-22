package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionChanges;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.DestinationPolicy;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Altera a conexão do workspace (ADR 0044), sobre a revisão que quem pede
 * leu, dentro da política de destinos. O tipo não muda. O segredo novo
 * vai para o cofre antes da conexão, e o segredo tirado sai do cofre depois
 * dela, para a conexão nunca dizer que tem um segredo que não existe.
 */
public final class ChangeConnection {

  private static final String TYPE_IS_FIXED = "O tipo da conexão não muda.";

  /**
   * NOTE: campo nulo fica como está; nos cabeçalhos, o texto vazio os tira.
   * {@code type}, quando vem, precisa ser o da conexão. {@code expected} é a
   * revisão que quem pede leu ({@code If-Match}).
   */
  public record Command(WorkspaceId workspace, ConnectionId connection,
      String type, ConnectionChanges changes, long expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(connection, "connection");
      Objects.requireNonNull(changes, "changes");
    }
  }

  private final Grants grants;
  private final Connections connections;
  private final ConnectionSecrets secrets;
  private final Clock clock;
  private final DestinationPolicy destinations;

  public ChangeConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets, Clock clock, DestinationPolicy destinations) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
  }

  public Uni<Connection> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> ConnectionLookup.require(connections,
            command.workspace(), command.connection()))
        .invoke(read -> read.requireRevision(command.expected()))
        .flatMap(read -> save(read, command));
  }

  private Uni<Connection> save(Connection read, Command command) {
    requireSameType(read, command.type());
    Connection changed = read.change(command.changes(), clock.instant());
    if (changed == read) {
      return Uni.createFrom().item(read);
    }
    destinations.require(changed);
    ConnectionSecret secret = command.changes().secret();
    return storeNew(changed, secret)
        .flatMap(stored -> connections.replace(read, changed)
            .onFailure().recoverWithUni(failure -> forgetNew(read, secret,
                failure)))
        .flatMap(replaced -> removeDropped(read, changed))
        .replaceWith(changed);
  }

  private static void requireSameType(Connection read, String type) {
    if (type != null && !type.equals(read.type().value())) {
      throw ProcessError.invalidInput(TYPE_IS_FIXED);
    }
  }

  private Uni<Void> storeNew(Connection changed, ConnectionSecret secret) {
    if (secret == null) {
      return Uni.createFrom().voidItem();
    }
    return secrets.store(changed.workspace(), changed.id(), secret);
  }

  /**
   * Tira o segredo gravado para uma conexão que não tinha segredo e devolve a
   * falha da gravação.
   *
   * <p>
   * WHY: o segredo trocado de uma conexão que já tinha um não volta ao valor
   * anterior, que o serviço nunca leu; quem pediu vê a falha e repete.
   */
  private Uni<Void> forgetNew(Connection read, ConnectionSecret secret,
      Throwable failure) {
    if (secret == null || read.secretConfigured()) {
      return Uni.createFrom().failure(failure);
    }
    return SecretRollback.failAfterRemoving(secrets, read.workspace(),
        read.id(), failure);
  }

  private Uni<Void> removeDropped(Connection read, Connection changed) {
    if (!read.secretConfigured() || changed.secretConfigured()) {
      return Uni.createFrom().voidItem();
    }
    return secrets.remove(changed.workspace(), changed.id());
  }
}
