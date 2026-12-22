package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import io.smallrye.mutiny.Uni;

/**
 * Tira do cofre o segredo gravado para uma conexão que não chegou a ser
 * gravada, e devolve a falha da gravação, que é a que quem pediu precisa ver.
 *
 * <p>
 * WHY: se o cofre também falhar, a falha dele vai como suprimida da original;
 * o segredo que sobra pertence a uma conexão que diz não ter segredo (ou que
 * não existe) e nunca é lido.
 */
final class SecretRollback {

  private SecretRollback() {
  }

  static Uni<Void> failAfterRemoving(ConnectionSecrets secrets,
      WorkspaceId workspace, ConnectionId connection, Throwable failure) {
    return secrets.remove(workspace, connection).onItemOrFailure()
        .transformToUni((removed, notRemoved) -> {
          if (notRemoved != null) {
            failure.addSuppressed(notRemoved);
          }
          return Uni.createFrom().<Void>failure(failure);
        });
  }
}
