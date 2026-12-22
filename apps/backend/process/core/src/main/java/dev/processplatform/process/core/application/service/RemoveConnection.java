package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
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
      long expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(connection, "connection");
    }
  }

  private final Grants grants;
  private final Connections connections;
  private final ConnectionSecrets secrets;

  public RemoveConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> ConnectionLookup.require(connections,
            command.workspace(), command.connection()))
        .invoke(read -> read.requireRevision(command.expected()))
        .flatMap(read -> connections.remove(read)
            .flatMap(removed -> removeSecretOf(read)));
  }

  private Uni<Void> removeSecretOf(Connection removed) {
    if (removed.type() != ConnectionType.HTTP) {
      return Uni.createFrom().voidItem();
    }
    return secrets.remove(removed.workspace(), removed.id());
  }
}
