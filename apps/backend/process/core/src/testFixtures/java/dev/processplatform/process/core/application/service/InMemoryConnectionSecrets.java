package dev.processplatform.process.core.application.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import io.smallrye.mutiny.Uni;

/**
 * O cofre de segredos em memória, com a falha programável de cada operação
 * para os testes de compensação.
 */
public class InMemoryConnectionSecrets implements ConnectionSecrets {

  private final Map<String, String> values = new HashMap<>();
  private RuntimeException nextStoreFailure;
  private RuntimeException nextRemoveFailure;

  public void clear() {
    values.clear();
    nextStoreFailure = null;
    nextRemoveFailure = null;
  }

  public int size() {
    return values.size();
  }

  public Optional<String> valueOf(WorkspaceId workspace, ConnectionId id) {
    return Optional.ofNullable(values.get(key(workspace, id)));
  }

  public void failNextStore(RuntimeException failure) {
    nextStoreFailure = failure;
  }

  public void failNextRemove(RuntimeException failure) {
    nextRemoveFailure = failure;
  }

  @Override
  public Uni<Void> store(WorkspaceId workspace, ConnectionId connection,
      ConnectionSecret secret) {
    return Uni.createFrom().voidItem().invoke(() -> {
      RuntimeException failure = nextStoreFailure;
      nextStoreFailure = null;
      if (failure != null) {
        throw failure;
      }
      values.put(key(workspace, connection), secret.reveal());
    });
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, ConnectionId connection) {
    return Uni.createFrom().voidItem().invoke(() -> {
      RuntimeException failure = nextRemoveFailure;
      nextRemoveFailure = null;
      if (failure != null) {
        throw failure;
      }
      values.remove(key(workspace, connection));
    });
  }

  private static String key(WorkspaceId workspace, ConnectionId id) {
    return workspace.value() + "/" + id.value();
  }
}
