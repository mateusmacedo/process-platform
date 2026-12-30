package dev.processplatform.integration.consumer.adapters.out.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.IntegrationError;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ResourceNotFoundException;

class CognitoClientRemovalTest {

  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final String POOL = "pool-1";

  private final CognitoIdentityProviderAsyncClient cognito = mock(
      CognitoIdentityProviderAsyncClient.class);
  private final CognitoClientRemoval removal = new CognitoClientRemoval(
      cognito, POOL);

  private void delete() {
    removal.delete("client-1").await().atMost(PATIENCE);
  }

  private void answersTheDeletion(Throwable failure) {
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
  }

  private static ResourceNotFoundException notFound() {
    return ResourceNotFoundException.builder().message("sumiu").build();
  }

  @Test
  void deletesTheClientOfThePool() {
    when(cognito.deleteUserPoolClient(any(DeleteUserPoolClientRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            DeleteUserPoolClientResponse.builder().build()));

    delete();

    ArgumentCaptor<DeleteUserPoolClientRequest> captor = ArgumentCaptor
        .forClass(DeleteUserPoolClientRequest.class);
    verify(cognito).deleteUserPoolClient(captor.capture());
    assertEquals(POOL, captor.getValue().userPoolId());
    assertEquals("client-1", captor.getValue().clientId());
    verify(cognito, never())
        .describeUserPool(any(DescribeUserPoolRequest.class));
  }

  @Test
  void countsAClientThatIsAlreadyGoneAsDeletedOnceThePoolAnswers() {
    answersTheDeletion(new CompletionException(notFound()));
    when(cognito.describeUserPool(any(DescribeUserPoolRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            DescribeUserPoolResponse.builder().build()));

    delete();

    verify(cognito).describeUserPool(any(DescribeUserPoolRequest.class));
  }

  @Test
  void failsWhenThePoolThatWouldHoldTheClientIsMissing() {
    answersTheDeletion(notFound());
    when(cognito.describeUserPool(any(DescribeUserPoolRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(notFound()));

    assertThrows(IntegrationError.class, this::delete);
  }

  @Test
  void failsWhenTheConfirmationCannotBeAsked() {
    answersTheDeletion(notFound());
    when(cognito.describeUserPool(any(DescribeUserPoolRequest.class)))
        .thenReturn(CompletableFuture
            .failedFuture(new IllegalStateException("sem resposta")));

    assertThrows(IntegrationError.class, this::delete);
  }

  @Test
  void failsOnAnyOtherProviderError() {
    answersTheDeletion(new IllegalStateException("falha"));

    assertThrows(IntegrationError.class, this::delete);
  }
}
