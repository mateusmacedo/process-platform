package dev.processplatform.integration.core.application.service;

import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import io.smallrye.mutiny.Uni;

/**
 * Tira do cofre o segredo de uma inscrição que não chegou a ser gravada, e
 * devolve a falha da gravação, que é a que quem pediu precisa ver.
 *
 * <p>
 * WHY: se o cofre também falhar, a falha dele vai como suprimida da original; o
 * segredo que sobra pertence a uma inscrição que não existe, e nunca é lido.
 */
final class SecretRollback {

  private SecretRollback() {
  }

  static Uni<Void> failAfterRemoving(WebhookSecrets secrets,
      WorkspaceId workspace, WebhookId webhook, Throwable failure) {
    return secrets.remove(workspace, webhook).onItemOrFailure()
        .transformToUni((removed, notRemoved) -> {
          if (notRemoved != null) {
            failure.addSuppressed(notRemoved);
          }
          return Uni.createFrom().<Void>failure(failure);
        });
  }
}
