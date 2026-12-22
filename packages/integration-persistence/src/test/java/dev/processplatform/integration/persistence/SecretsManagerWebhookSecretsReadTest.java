package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.persistence.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;

class SecretsManagerWebhookSecretsReadTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final String STORED = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";

  private final SecretsManagerAsyncClient client = mock(
      SecretsManagerAsyncClient.class);
  private final SecretsManagerWebhookSecrets secrets = new SecretsManagerWebhookSecrets(
      client,
      new WebhookSecretPrefix("process-platform/test/integration/webhooks/"));

  @Test
  @SuppressWarnings("unchecked")
  void readsTheSecretOfTheSubscriptionByItsName() {
    when(client.getSecretValue(any(Consumer.class))).thenReturn(
        CompletableFuture.completedFuture(GetSecretValueResponse.builder()
            .secretString(STORED).build()));

    WebhookSecret secret = secrets.read(WORKSPACE, WEBHOOK).await()
        .indefinitely();

    assertEquals(STORED, secret.reveal());
    assertEquals("process-platform/test/integration/webhooks/w-1/sub-1",
        requestedName());
  }

  @Test
  @SuppressWarnings("unchecked")
  void readsNothingWhenTheSecretDoesNotExist() {
    when(client.getSecretValue(any(Consumer.class))).thenReturn(
        CompletableFuture.failedFuture(ResourceNotFoundException.builder()
            .message("segredo ausente").build()));

    assertNull(secrets.read(WORKSPACE, WEBHOOK).await().indefinitely());
  }

  @Test
  @SuppressWarnings("unchecked")
  void refusesAStoredValueThatIsNotASecret() {
    when(client.getSecretValue(any(Consumer.class))).thenReturn(
        CompletableFuture.completedFuture(GetSecretValueResponse.builder()
            .secretString("lixo").build()));

    var pending = secrets.read(WORKSPACE, WEBHOOK);
    assertThrows(RuntimeException.class, () -> awaitResult(pending));
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private String requestedName() {
    ArgumentCaptor<Consumer> captor = ArgumentCaptor.forClass(Consumer.class);
    verify(client).getSecretValue(captor.capture());
    GetSecretValueRequest.Builder builder = GetSecretValueRequest.builder();
    ((Consumer<GetSecretValueRequest.Builder>) captor.getValue())
        .accept(builder);
    return builder.build().secretId();
  }

}
