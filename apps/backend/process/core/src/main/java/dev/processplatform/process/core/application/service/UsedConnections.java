package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceConnections;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Connections;
import io.smallrye.mutiny.Uni;

/**
 * Lê do workspace as conexões que os blocos do desenho usam, para a validação
 * ficar pura (ADR 0044), como {@link CalledVersions} faz com as versões
 * chamadas. A conexão de outro workspace não é lida: para o pedido, ela não
 * existe.
 */
final class UsedConnections {

  /**
   * WHY: cada conexão distinta do desenho custa uma leitura; o teto, o mesmo
   * das leituras em paralelo do board e do access, evita que um rascunho com
   * milhares de conexões dispare milhares de leituras de uma vez.
   */
  static final int CONCURRENCY = 4;

  private UsedConnections() {
  }

  static Uni<WorkspaceConnections> of(Connections connections,
      WorkspaceId workspace, Set<ConnectionId> used) {
    if (used.isEmpty()) {
      return Uni.createFrom().item(WorkspaceConnections.none());
    }
    List<Uni<Optional<Connection>>> reads = used.stream()
        .map(id -> connections.find(workspace, id).map(Optional::ofNullable))
        .toList();
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(UsedConnections::found);
  }

  private static WorkspaceConnections found(
      List<Optional<Connection>> read) {
    List<Connection> existing = new ArrayList<>();
    for (Optional<Connection> connection : read) {
      connection.ifPresent(existing::add);
    }
    return WorkspaceConnections.of(existing);
  }
}
