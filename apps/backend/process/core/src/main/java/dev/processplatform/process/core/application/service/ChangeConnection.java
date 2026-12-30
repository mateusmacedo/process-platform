package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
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
      String type, ConnectionChanges changes, long expected,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(connection, "connection");
      Objects.requireNonNull(changes, "changes");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Connections connections;
  private final ConnectionSecrets secrets;
  private final Clock clock;
  private final DestinationPolicy destinations;

  public ChangeConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets, Clock clock, DestinationPolicy destinations,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Connection> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> repeated(command,
                stored.result(Connection.class)),
                context -> ConnectionLookup
                    .require(connections, command.workspace(),
                        command.connection())
                    .invoke(read -> read.requireRevision(command.expected()))
                    .flatMap(read -> save(read, command, context))));
  }

  /**
   * WHY: a primeira tentativa pode ter gravado a conexão e falhado ao tirar o
   * segredo que o pedido tirava; a repetição o tira, salvo se a conexão ganhou
   * outro segredo depois.
   */
  private Uni<Connection> repeated(Command command, Connection stored) {
    if (!command.changes().removeSecret() || stored.secretConfigured()
        || stored.type() != ConnectionType.HTTP) {
      return Uni.createFrom().item(stored);
    }
    return connections.find(stored.workspace(), stored.id())
        .flatMap(current -> current != null && current.secretConfigured()
            ? Uni.createFrom().voidItem()
            : secrets.remove(stored.workspace(), stored.id()))
        .replaceWith(stored);
  }

  private Uni<Connection> save(Connection read, Command command,
      CommandContext context) {
    requireSameType(read, command.type());
    Connection changed = read.change(command.changes(), clock.instant());
    if (changed == read) {
      return receipts.save(read.workspace(), context, read).replaceWith(read);
    }
    destinations.require(changed);
    ConnectionSecret secret = command.changes().secret();
    return storeNew(changed, secret)
        .flatMap(stored -> connections.replace(read, changed, context)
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
   * anterior, que o serviço nunca leu; quem pediu vê a falha e repete. O
   * segredo fica também em desfecho desconhecido e na disputa em curso
   * ({@code conflict}), porque o nome dele no cofre é o da conexão, o mesmo de
   * quem pode estar gravando.
   */
  private Uni<Void> forgetNew(Connection read, ConnectionSecret secret,
      Throwable failure) {
    if (secret == null || read.secretConfigured()
        || !(failure instanceof ProcessError refused)
        || refused.code() == ProcessError.Code.CONFLICT) {
      return Uni.createFrom().failure(failure);
    }
    return connections.find(read.workspace(), read.id())
        .flatMap(current -> current != null && current.secretConfigured()
            ? Uni.createFrom().<Void>failure(failure)
            : SecretRollback.failAfterRemoving(secrets, read.workspace(),
                read.id(), failure));
  }

  private Uni<Void> removeDropped(Connection read, Connection changed) {
    if (!read.secretConfigured() || changed.secretConfigured()) {
      return Uni.createFrom().voidItem();
    }
    return secrets.remove(changed.workspace(), changed.id());
  }
}
