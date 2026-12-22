package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerServiceClientConfiguration;
import software.amazon.awssdk.services.secretsmanager.model.CreateSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.CreateSecretResponse;
import software.amazon.awssdk.services.secretsmanager.model.DeleteSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.DeleteSecretResponse;
import software.amazon.awssdk.services.secretsmanager.model.PutSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.PutSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.ResourceExistsException;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;

class SecretsManagerConnectionSecretsTest {

  private static final ConnectionId ID = new ConnectionId("c-1");
  private static final String NAME = "process-platform/test/process/connections/w-1/c-1";
  private static final String VALUE = "Bearer s3cr3t";

  /** O Secrets Manager em memória, com a falha dada para cada operação. */
  private static final class Secrets implements SecretsManagerAsyncClient {

    private final List<CreateSecretRequest> created = new ArrayList<>();
    private final List<PutSecretValueRequest> replaced = new ArrayList<>();
    private final List<DeleteSecretRequest> deleted = new ArrayList<>();
    private AwsServiceException createFailure;
    private AwsServiceException deleteFailure;

    @Override
    public CompletableFuture<CreateSecretResponse> createSecret(
        CreateSecretRequest request) {
      created.add(request);
      if (createFailure != null) {
        return CompletableFuture.failedFuture(createFailure);
      }
      return CompletableFuture
          .completedFuture(CreateSecretResponse.builder().build());
    }

    @Override
    public CompletableFuture<PutSecretValueResponse> putSecretValue(
        PutSecretValueRequest request) {
      replaced.add(request);
      return CompletableFuture
          .completedFuture(PutSecretValueResponse.builder().build());
    }

    @Override
    public CompletableFuture<DeleteSecretResponse> deleteSecret(
        DeleteSecretRequest request) {
      deleted.add(request);
      if (deleteFailure != null) {
        return CompletableFuture.failedFuture(deleteFailure);
      }
      return CompletableFuture
          .completedFuture(DeleteSecretResponse.builder().build());
    }

    @Override
    public String serviceName() {
      return "secretsmanager";
    }

    @Override
    public SecretsManagerServiceClientConfiguration serviceClientConfiguration() {
      return SecretsManagerServiceClientConfiguration.builder().build();
    }

    @Override
    public void close() {
      created.clear();
    }
  }

  private final Secrets client = new Secrets();
  private final SecretsManagerConnectionSecrets secrets = new SecretsManagerConnectionSecrets(
      client,
      new ConnectionSecretPrefix("process-platform/test/process/connections/"));

  @Test
  void createsTheSecretUnderThePrefixWithTheValueAsText() {
    await(secrets.store(WS, ID, ConnectionSecret.of(VALUE)));

    assertEquals(NAME, client.created.get(0).name());
    assertEquals(VALUE, client.created.get(0).secretString());
    assertTrue(client.replaced.isEmpty());
  }

  @Test
  void replacesTheValueOfASecretThatAlreadyExists() {
    client.createFailure = ResourceExistsException.builder()
        .message("exists").build();

    await(secrets.store(WS, ID, ConnectionSecret.of(VALUE)));

    assertEquals(NAME, client.replaced.get(0).secretId());
    assertEquals(VALUE, client.replaced.get(0).secretString());
  }

  @Test
  void deletesTheSecretWithoutRecovery() {
    await(secrets.remove(WS, ID));

    assertEquals(NAME, client.deleted.get(0).secretId());
    assertTrue(client.deleted.get(0).forceDeleteWithoutRecovery());
  }

  @Test
  void treatsAMissingSecretAsAlreadyRemoved() {
    client.deleteFailure = ResourceNotFoundException.builder()
        .message("missing").build();

    await(secrets.remove(WS, ID));

    assertEquals(1, client.deleted.size());
  }

  @Test
  void passesOnAnyOtherFailureOfTheVault() {
    client.deleteFailure = AwsServiceException.builder().message("down")
        .build();
    Uni<Void> removing = secrets.remove(WS, ID);

    assertThrows(AwsServiceException.class, () -> await(removing));
  }

  @Test
  void requiresAPrefixEndingWithASlash() {
    assertThrows(IllegalArgumentException.class,
        () -> new ConnectionSecretPrefix("process-platform/test"));
    assertThrows(IllegalArgumentException.class,
        () -> new ConnectionSecretPrefix(" "));
    assertFalse(new ConnectionSecretPrefix("p/").nameOf(WS, ID).isBlank());
  }
}
