package dev.processplatform.process.adapters.out.persistence;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.ResourceExistsException;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;

/**
 * Os segredos das conexões no Secrets Manager (ADR 0044), um por conexão, com
 * o nome {@code <prefixo><workspace>/<conexão>}. O valor guardado é o texto
 * do segredo, como o worker o põe no cabeçalho de autenticação.
 *
 * <p>
 * NOTE: o valor só passa ao cliente do Secrets Manager; as falhas do cliente
 * citam o nome do segredo, nunca o valor.
 */
@ApplicationScoped
public class SecretsManagerConnectionSecrets implements ConnectionSecrets {

  private static final Logger LOG = Logger
      .getLogger(SecretsManagerConnectionSecrets.class);

  private final SecretsManagerAsyncClient secrets;
  private final ConnectionSecretPrefix prefix;

  SecretsManagerConnectionSecrets(SecretsManagerAsyncClient secrets,
      ConnectionSecretPrefix prefix) {
    this.secrets = secrets;
    this.prefix = prefix;
  }

  /** Cria o segredo; se ele já existe, grava o valor novo como corrente. */
  @Override
  public Uni<Void> store(WorkspaceId workspace, ConnectionId connection,
      ConnectionSecret secret) {
    String name = prefix.nameOf(workspace, connection);
    return Uni.createFrom()
        .completionStage(() -> secrets.createSecret(request -> request
            .name(name).secretString(secret.reveal())))
        .replaceWithVoid().onFailure(ResourceExistsException.class)
        .recoverWithUni(exists -> replace(name, secret));
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, ConnectionId connection) {
    String name = prefix.nameOf(workspace, connection);
    return Uni.createFrom()
        .completionStage(() -> secrets.deleteSecret(request -> request
            .secretId(name).forceDeleteWithoutRecovery(true)))
        .replaceWithVoid().onFailure(ResourceNotFoundException.class)
        .recoverWithNull().onFailure()
        .invoke(failure -> LOG.warnf(
            "Orphan connection secret kept workspaceId=%s connectionId=%s"
                + " error=%s",
            workspace.value(), connection.value(),
            failure.getClass().getSimpleName()));
  }

  private Uni<Void> replace(String name, ConnectionSecret secret) {
    return Uni.createFrom()
        .completionStage(() -> secrets.putSecretValue(request -> request
            .secretId(name).secretString(secret.reveal())))
        .replaceWithVoid();
  }
}
