package dev.processplatform.integration.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.CreateSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.CreateSecretResponse;
import software.amazon.awssdk.services.secretsmanager.model.DeleteSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.DeleteSecretResponse;
import software.amazon.awssdk.services.secretsmanager.model.PutSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.PutSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.ResourceExistsException;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;

class SecretsManagerWebhookSecretsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final String NAME = "process-platform/test/integration/webhooks/w-1/sub-1";

  /** O Secrets Manager em memória, que guarda o valor por nome. */
  private static final class Secrets implements SecretsManagerAsyncClient {

    final Map<String, String> values = new HashMap<>();

    @Override
    public CompletableFuture<CreateSecretResponse> createSecret(
        CreateSecretRequest request) {
      if (values.containsKey(request.name())) {
        return CompletableFuture.failedFuture(ResourceExistsException.builder()
            .message("existe").build());
      }
      values.put(request.name(), request.secretString());
      return CompletableFuture.completedFuture(CreateSecretResponse.builder()
          .name(request.name()).build());
    }

    @Override
    public CompletableFuture<PutSecretValueResponse> putSecretValue(
        PutSecretValueRequest request) {
      values.put(request.secretId(), request.secretString());
      return CompletableFuture.completedFuture(
          PutSecretValueResponse.builder().build());
    }

    @Override
    public CompletableFuture<DeleteSecretResponse> deleteSecret(
        DeleteSecretRequest request) {
      if (values.remove(request.secretId()) == null) {
        return CompletableFuture.failedFuture(ResourceNotFoundException
            .builder().message("ausente").build());
      }
      return CompletableFuture.completedFuture(
          DeleteSecretResponse.builder().build());
    }

    @Override
    public String serviceName() {
      return "secretsmanager";
    }

    @Override
    public void close() {
      values.clear();
    }
  }

  private final Secrets secrets = new Secrets();

  private SecretsManagerWebhookSecrets adapter() {
    return new SecretsManagerWebhookSecrets(secrets, new WebhookSecretPrefix(
        "process-platform/test/integration/webhooks/"));
  }

  @Test
  void storeCreatesTheSecretUnderThePrefixAndReturnsItsName() {
    WebhookSecret secret = WebhookSecret.generate(new SecureRandom());

    String reference = adapter().store(WORKSPACE, WEBHOOK, secret)
        .await().indefinitely();

    assertEquals(NAME, reference);
    assertEquals(secret.reveal(), secrets.values.get(NAME));
  }

  @Test
  void storeReplacesTheValueWhenTheSecretAlreadyExists() {
    WebhookSecret first = WebhookSecret.generate(new SecureRandom());
    WebhookSecret second = WebhookSecret.generate(new SecureRandom());
    SecretsManagerWebhookSecrets adapter = adapter();
    adapter.store(WORKSPACE, WEBHOOK, first).await().indefinitely();

    adapter.store(WORKSPACE, WEBHOOK, second).await().indefinitely();

    assertEquals(second.reveal(), secrets.values.get(NAME));
  }

  @Test
  void removeDeletesTheSecretAndIgnoresAnAbsentOne() {
    SecretsManagerWebhookSecrets adapter = adapter();
    adapter.store(WORKSPACE, WEBHOOK, WebhookSecret.generate(
        new SecureRandom())).await().indefinitely();

    adapter.remove(WORKSPACE, WEBHOOK).await().indefinitely();
    adapter.remove(WORKSPACE, WEBHOOK).await().indefinitely();

    assertFalse(secrets.values.containsKey(NAME));
  }
}
