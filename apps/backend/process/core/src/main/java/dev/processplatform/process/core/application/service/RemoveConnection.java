package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tira a conexão do workspace e, no HTTP, o segredo dela (ADR 0044), sobre a
 * revisão que quem pede leu. A conexão que alguma versão publicada usa não
 * sai ({@code connection_in_use}).
 *
 * <p>
 * NOTE: o segredo sai depois da conexão, para a conexão que ficou nunca
 * perder o segredo; a conexão HTTP sem segredo também passa pelo cofre, que
 * não falha quando ele não existe e limpa o que uma troca interrompida deixou.
 */
public final class RemoveConnection {

  /** NOTE: {@code expected} é a revisão que quem pede leu ({@code If-Match}). */
  public record Command(WorkspaceId workspace, ConnectionId connection,
      long expected,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(connection, "connection");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Connections connections;
  private final ConnectionSecrets secrets;

  public RemoveConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> removeSecretAgain(command),
                context -> remove(command, context)));
  }

  private Uni<Void> remove(Command command, CommandContext context) {
    return ConnectionLookup
        .require(connections, command.workspace(), command.connection())
        .invoke(read -> read.requireRevision(command.expected()))
        .flatMap(read -> connections.remove(read, context)
            .flatMap(removed -> removeSecretOf(read)));
  }

  /**
   * WHY: a primeira tentativa pode ter tirado a conexão e falhado no cofre. O
   * id não volta a existir, e tirar um segredo ausente não falha.
   */
  private Uni<Void> removeSecretAgain(Command command) {
    return secrets.remove(command.workspace(), command.connection());
  }

  private Uni<Void> removeSecretOf(Connection removed) {
    if (removed.type() != ConnectionType.HTTP) {
      return Uni.createFrom().voidItem();
    }
    return secrets.remove(removed.workspace(), removed.id());
  }
}
