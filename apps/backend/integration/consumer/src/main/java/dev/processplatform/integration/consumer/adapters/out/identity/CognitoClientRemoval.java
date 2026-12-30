package dev.processplatform.integration.consumer.adapters.out.identity;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.port.out.MachineClientRemoval;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ResourceNotFoundException;

/**
 * A remoção do app client de máquina na exclusão do workspace.
 *
 * <p>
 * WHY: o consumidor só tem a permissão de apagar e de ler o pool; criar client é
 * da API.
 */
@ApplicationScoped
public class CognitoClientRemoval implements MachineClientRemoval {

  private final CognitoIdentityProviderAsyncClient client;
  private final String userPoolId;

  CognitoClientRemoval(CognitoIdentityProviderAsyncClient client,
      @ConfigProperty(
          name = "integration.identity.user-pool-id") String userPoolId) {
    this.client = client;
    this.userPoolId = userPoolId;
  }

  /** WHY: o client que já não existe conta como apagado, na reentrega. */
  @Override
  public Uni<Void> delete(String clientId) {
    DeleteUserPoolClientRequest request = DeleteUserPoolClientRequest.builder()
        .userPoolId(userPoolId)
        .clientId(clientId)
        .build();
    return Uni.createFrom().completionStage(
        () -> client.deleteUserPoolClient(request))
        .replaceWithVoid()
        .onFailure(ResourceNotFoundException.class)
        .recoverWithUni(() -> confirmedPool())
        .onFailure()
        .transform(IntegrationError::identityProviderUnavailable);
  }

  /**
   * WHY: "não encontrado" também é a resposta para um pool ausente ou um id de
   * pool errado, e aí o client pode continuar vivo.
   */
  private Uni<Void> confirmedPool() {
    DescribeUserPoolRequest request = DescribeUserPoolRequest.builder()
        .userPoolId(userPoolId)
        .build();
    return Uni.createFrom().completionStage(
        () -> client.describeUserPool(request))
        .replaceWithVoid();
  }
}
