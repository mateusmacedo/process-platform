package dev.processplatform.integration.adapters.out.identity;

import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.smallrye.mutiny.Uni;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.config.IntegrationConfig;
import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.MachineClient;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CreateUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CreateUserPoolClientResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.OAuthFlowType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ResourceNotFoundException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserPoolClientType;

class CognitoMachineClientsTest {

  private static final String POOL = "pool-test";
  private static final String SCOPE = "process-platform-services/integrations.ingest";

  private final CognitoIdentityProviderAsyncClient cognito = mock(
      CognitoIdentityProviderAsyncClient.class);
  private final CognitoMachineClients clients = new CognitoMachineClients(
      cognito, config());

  @Test
  void createReturnsTheClientIdAndItsSecret() {
    when(cognito.createUserPoolClient(any(CreateUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            CreateUserPoolClientResponse.builder().userPoolClient(
                UserPoolClientType.builder().clientId("client-1")
                    .clientSecret("secret-1").build())
                .build()));

    MachineClient client = clients.create("Fila", SCOPE)
        .await().indefinitely();

    assertEquals("client-1", client.clientId());
    assertEquals("secret-1", client.clientSecret());
  }

  @Test
  void createAsksForASecretAndClientCredentialsOnTheScope() {
    when(cognito.createUserPoolClient(any(CreateUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            CreateUserPoolClientResponse.builder().userPoolClient(
                UserPoolClientType.builder().clientId("c").clientSecret("s")
                    .build())
                .build()));

    clients.create("Fila", SCOPE).await().indefinitely();

    ArgumentCaptor<CreateUserPoolClientRequest> captor = ArgumentCaptor
        .forClass(CreateUserPoolClientRequest.class);
    verify(cognito).createUserPoolClient(captor.capture());
    CreateUserPoolClientRequest request = captor.getValue();
    assertEquals(POOL, request.userPoolId());
    assertEquals("Fila", request.clientName());
    assertEquals(Boolean.TRUE, request.generateSecret());
    assertEquals(OAuthFlowType.CLIENT_CREDENTIALS,
        request.allowedOAuthFlows().get(0));
    assertEquals(Boolean.TRUE, request.allowedOAuthFlowsUserPoolClient());
    assertEquals(SCOPE, request.allowedOAuthScopes().get(0));
  }

  @Test
  void createHidesTheProviderErrorBehindAFixedMessage() {
    when(cognito.createUserPoolClient(any(CreateUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            new RuntimeException("detalhe interno")));

    Uni<?> pending = clients.create("Fila", SCOPE);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals("O provedor de identidade não respondeu. Tente de novo em"
        + " instantes.", error.getMessage());
  }

  @Test
  void deleteRemovesTheClient() {
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            DeleteUserPoolClientResponse.builder().build()));

    clients.delete("client-1").await().indefinitely();

    ArgumentCaptor<DeleteUserPoolClientRequest> captor = ArgumentCaptor
        .forClass(DeleteUserPoolClientRequest.class);
    verify(cognito).deleteUserPoolClient(captor.capture());
    assertEquals(POOL, captor.getValue().userPoolId());
    assertEquals("client-1", captor.getValue().clientId());
  }

  @Test
  void deleteSucceedsWhenTheClientIsAlreadyGone() {
    when(cognito.describeUserPool(any(DescribeUserPoolRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            DescribeUserPoolResponse.builder().build()));
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ResourceNotFoundException.builder().message("sumiu").build()));

    clients.delete("client-1").await().indefinitely();
  }

  @Test
  void deleteFailsOnAnyOtherProviderError() {
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            new RuntimeException("falha")));

    Uni<?> pending = clients.delete("client-1");
    assertThrows(IntegrationError.class, () -> awaitResult(pending));
  }

  @Test
  void deleteSucceedsWhenTheMissingClientIsWrappedInACompletionException() {
    when(cognito.describeUserPool(any(DescribeUserPoolRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            DescribeUserPoolResponse.builder().build()));
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(new CompletionException(
            ResourceNotFoundException.builder().message("sumiu").build())));

    clients.delete("client-1").await().indefinitely();
  }

  @Test
  void deleteFailsWhenThePoolThatWouldHoldTheClientIsMissing() {
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ResourceNotFoundException.builder().message("sumiu").build()));
    when(cognito.describeUserPool(any(DescribeUserPoolRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ResourceNotFoundException.builder().message("sem pool").build()));

    Uni<?> pending = clients.delete("client-1");

    assertThrows(IntegrationError.class, () -> awaitResult(pending));
    ArgumentCaptor<DescribeUserPoolRequest> captor = ArgumentCaptor
        .forClass(DescribeUserPoolRequest.class);
    verify(cognito).describeUserPool(captor.capture());
    assertEquals(POOL, captor.getValue().userPoolId());
  }

  @Test
  void createHidesAProviderErrorWrappedInACompletionException() {
    when(cognito.createUserPoolClient(any(CreateUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(new CompletionException(
            new RuntimeException("detalhe interno"))));

    Uni<?> pending = clients.create("Fila", SCOPE);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals("detalhe interno", error.getCause().getMessage());
  }

  @Test
  void deleteFailsWhenTheCompletionExceptionHasNoCause() {
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            new CompletionException("sem causa", null)));

    Uni<?> pending = clients.delete("client-1");
    assertThrows(IntegrationError.class, () -> awaitResult(pending));
  }

  private static IntegrationConfig config() {
    IntegrationConfig config = mock(IntegrationConfig.class);
    IntegrationConfig.Identity identity = mock(
        IntegrationConfig.Identity.class);
    when(config.identity()).thenReturn(identity);
    when(identity.userPoolId()).thenReturn(POOL);
    return config;
  }
}
