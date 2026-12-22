package dev.processplatform.process.core.domain.model;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * As conexões do workspace que os blocos do desenho citam, lidas antes da
 * validação, para ela ficar pura (ADR 0044), como as versões chamadas em
 * {@code PublishedGraphs}: o tipo de cada uma pelo id. A citada que não está
 * aqui não existe no workspace.
 */
public final class WorkspaceConnections {

  private static final WorkspaceConnections NONE = new WorkspaceConnections(
      Map.of());

  private final Map<ConnectionId, ConnectionType> types;

  private WorkspaceConnections(Map<ConnectionId, ConnectionType> types) {
    this.types = Map.copyOf(types);
  }

  /** Nenhuma conexão: toda conexão citada falta no workspace. */
  public static WorkspaceConnections none() {
    return NONE;
  }

  /** As conexões lidas do workspace. */
  public static WorkspaceConnections of(Collection<Connection> found) {
    Map<ConnectionId, ConnectionType> types = new HashMap<>();
    for (Connection connection : found) {
      types.put(connection.id(), connection.type());
    }
    return new WorkspaceConnections(types);
  }

  /** O tipo da conexão, ou vazio quando ela não existe no workspace. */
  public Optional<ConnectionType> typeOf(ConnectionId id) {
    return Optional.ofNullable(types.get(id));
  }
}
