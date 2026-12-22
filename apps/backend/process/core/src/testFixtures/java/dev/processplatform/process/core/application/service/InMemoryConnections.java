package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Connections;
import io.smallrye.mutiny.Uni;

/**
 * As conexões em memória, com as mesmas recusas do adaptador: nome único no
 * workspace, revisão conferida na alteração e na remoção e a conexão usada
 * por versão publicada que não sai.
 */
public class InMemoryConnections implements Connections {

  private final Map<String, Connection> connections = new HashMap<>();
  private final Set<String> used = new HashSet<>();

  public void clear() {
    connections.clear();
    used.clear();
  }

  public int size() {
    return connections.size();
  }

  public Connection get(WorkspaceId workspace, ConnectionId id) {
    return connections.get(key(workspace, id));
  }

  public boolean isUsed(WorkspaceId workspace, ConnectionId id) {
    return used.contains(key(workspace, id));
  }

  /**
   * Recusa com {@code conflict}, sem marcar nada, quando alguma conexão não
   * existe no workspace, como a transação da publicação.
   */
  public void requireAll(WorkspaceId workspace, Set<ConnectionId> ids) {
    for (ConnectionId id : ids) {
      if (get(workspace, id) == null) {
        throw ProcessError.conflict("conexão removida");
      }
    }
  }

  public void markUsed(WorkspaceId workspace, Set<ConnectionId> ids) {
    for (ConnectionId id : ids) {
      used.add(key(workspace, id));
    }
  }

  @Override
  public Uni<List<Connection>> list(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> {
      List<Connection> found = new ArrayList<>();
      for (Connection connection : connections.values()) {
        if (connection.workspace().equals(workspace)) {
          found.add(connection);
        }
      }
      found.sort(Comparator.comparing(Connection::nameKey)
          .thenComparing(connection -> connection.id().value()));
      return found;
    });
  }

  @Override
  public Uni<Connection> find(WorkspaceId workspace, ConnectionId id) {
    return Uni.createFrom().item(() -> get(workspace, id));
  }

  @Override
  public Uni<Void> add(Connection connection) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireNameFree(connection);
      connections.put(key(connection.workspace(), connection.id()),
          connection);
    });
  }

  @Override
  public Uni<Void> replace(Connection read, Connection changed) {
    return Uni.createFrom().voidItem().invoke(() -> {
      Connection stored = get(read.workspace(), read.id());
      if (stored == null || stored.revision() != read.revision()) {
        throw ProcessError.preconditionFailed("a conexão mudou");
      }
      requireNameFree(changed);
      connections.put(key(changed.workspace(), changed.id()), changed);
    });
  }

  @Override
  public Uni<Void> remove(Connection read) {
    return Uni.createFrom().voidItem().invoke(() -> {
      String key = key(read.workspace(), read.id());
      Connection stored = connections.get(key);
      if (stored == null) {
        throw ProcessError.connectionNotFound("conexão não encontrada");
      }
      if (stored.revision() != read.revision()) {
        throw ProcessError.preconditionFailed("a conexão mudou");
      }
      if (used.contains(key)) {
        throw ProcessError.connectionInUse("conexão usada");
      }
      connections.remove(key);
    });
  }

  private void requireNameFree(Connection connection) {
    for (Connection other : connections.values()) {
      boolean sameWorkspace = other.workspace()
          .equals(connection.workspace());
      boolean sameName = other.nameKey().equals(connection.nameKey());
      boolean otherConnection = !other.id().equals(connection.id());
      if (sameWorkspace && sameName && otherConnection) {
        throw ProcessError.connectionNameTaken("nome tomado");
      }
    }
  }

  private static String key(WorkspaceId workspace, ConnectionId id) {
    return workspace.value() + "/" + id.value();
  }
}
