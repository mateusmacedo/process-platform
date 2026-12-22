package dev.processplatform.integration.persistence;

import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.ResourceExistsException;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;

/**
 * Os segredos de assinatura no Secrets Manager (ADR 0048), um por inscrição,
 * com
 * o nome {@code <prefixo><workspace>/<inscrição>}.
 *
 * <p>
 * NOTE: o valor só passa ao cliente do Secrets Manager. As falhas do cliente
 * citam o nome do segredo, nunca o valor.
 */
@ApplicationScoped
public class SecretsManagerWebhookSecrets implements WebhookSecrets {

  private final SecretsManagerAsyncClient secrets;
  private final WebhookSecretPrefix prefix;

  public SecretsManagerWebhookSecrets(SecretsManagerAsyncClient secrets,
      WebhookSecretPrefix prefix) {
    this.secrets = secrets;
    this.prefix = prefix;
  }

  /** Cria o segredo; se ele já existe, grava o valor novo no lugar. */
  @Override
  public Uni<String> store(WorkspaceId workspace, WebhookId webhook,
      WebhookSecret secret) {
    String name = prefix.nameOf(workspace, webhook);
    return Uni.createFrom()
        .completionStage(() -> secrets.createSecret(request -> request
            .name(name).secretString(secret.reveal())))
        .replaceWith(name)
        .onFailure(ResourceExistsException.class)
        .recoverWithUni(exists -> replace(name, secret));
  }

  /** Apaga o segredo sem janela de recuperação; ausente já é o resultado. */
  @Override
  public Uni<Void> remove(WorkspaceId workspace, WebhookId webhook) {
    String name = prefix.nameOf(workspace, webhook);
    return Uni.createFrom()
        .completionStage(() -> secrets.deleteSecret(request -> request
            .secretId(name).forceDeleteWithoutRecovery(true)))
        .replaceWithVoid()
        .onFailure(ResourceNotFoundException.class)
        .recoverWithNull();
  }

  /** Lê o valor para assinar; o segredo ausente volta como {@code null}. */
  @Override
  public Uni<WebhookSecret> read(WorkspaceId workspace, WebhookId webhook) {
    String name = prefix.nameOf(workspace, webhook);
    return Uni.createFrom()
        .completionStage(() -> secrets.getSecretValue(request -> request
            .secretId(name)))
        .map(response -> WebhookSecret.parse(response.secretString()))
        .onFailure(ResourceNotFoundException.class)
        .recoverWithNull();
  }

  private Uni<String> replace(String name, WebhookSecret secret) {
    return Uni.createFrom()
        .completionStage(() -> secrets.putSecretValue(request -> request
            .secretId(name).secretString(secret.reveal())))
        .replaceWith(name);
  }
}
