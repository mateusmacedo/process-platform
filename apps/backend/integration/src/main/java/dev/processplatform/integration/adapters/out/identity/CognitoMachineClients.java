package dev.processplatform.integration.adapters.out.identity;

import dev.processplatform.integration.config.IntegrationConfig;
import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CreateUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.OAuthFlowType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ResourceNotFoundException;

/**
 * Os app clients de máquina do Cognito, um por integração de entrada. O segredo
 * sai só na resposta da criação; não vai para log, para mensagem de erro nem
 * para {@code toString}.
 *
 * <p>
 * WHY: o fluxo {@code client_credentials} é o único que o sistema de fora usa,
 * e o escopo vem de quem chama, para o núcleo decidir o que cada integração
 * pode.
 */
@ApplicationScoped
public class CognitoMachineClients implements MachineClients {

  private final CognitoIdentityProviderAsyncClient client;
  private final IntegrationConfig config;

  public CognitoMachineClients(CognitoIdentityProviderAsyncClient client,
      IntegrationConfig config) {
    this.client = client;
    this.config = config;
  }

  @Override
  public Uni<MachineClient> create(String name, String scope) {
    CreateUserPoolClientRequest request = CreateUserPoolClientRequest.builder()
        .userPoolId(config.identity().userPoolId())
        .clientName(name)
        .generateSecret(true)
        .allowedOAuthFlows(OAuthFlowType.CLIENT_CREDENTIALS)
        .allowedOAuthFlowsUserPoolClient(true)
        .allowedOAuthScopes(scope)
        .build();
    return Uni.createFrom().completionStage(
        () -> client.createUserPoolClient(request))
        .map(response -> new MachineClient(
            response.userPoolClient().clientId(),
            response.userPoolClient().clientSecret()))
        .onFailure().transform(CognitoMachineClients::unavailable);
  }

  /**
   * WHY: apagar de novo deve dar certo. Se a primeira tentativa apagou o client
   * e a resposta se perdeu, a repetição não pode falhar por "não encontrado".
   */
  @Override
  public Uni<Void> delete(String clientId) {
    DeleteUserPoolClientRequest request = DeleteUserPoolClientRequest.builder()
        .userPoolId(config.identity().userPoolId())
        .clientId(clientId)
        .build();
    return Uni.createFrom().completionStage(
        () -> client.deleteUserPoolClient(request))
        .replaceWithVoid()
        .onFailure(CognitoMachineClients::isMissing)
        .recoverWithUni(() -> confirmedPool())
        .onFailure().transform(CognitoMachineClients::unavailable);
  }

  /**
   * WHY: "não encontrado" também é a resposta para um pool ausente ou um id de
   * pool errado, e aí o client pode continuar vivo.
   */
  private Uni<Void> confirmedPool() {
    DescribeUserPoolRequest request = DescribeUserPoolRequest.builder()
        .userPoolId(config.identity().userPoolId())
        .build();
    return Uni.createFrom().completionStage(
        () -> client.describeUserPool(request))
        .replaceWithVoid();
  }

  private static boolean isMissing(Throwable failure) {
    return failure instanceof ResourceNotFoundException;
  }

  private static Throwable unavailable(Throwable failure) {
    return IntegrationError.identityProviderUnavailable(failure);
  }
}
