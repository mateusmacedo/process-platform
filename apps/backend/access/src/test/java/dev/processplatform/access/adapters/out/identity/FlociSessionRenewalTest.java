package dev.processplatform.access.adapters.out.identity;

import static dev.processplatform.access.adapters.out.identity.FlociCognito.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminInitiateAuthRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminSetUserPasswordRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AuthFlowType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AuthenticationResultType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CreateUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ExplicitAuthFlowsType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.NotAuthorizedException;

/**
 * O que a desativação de uma pessoa faz com a sessão dela no pool
 * {@code process-platform-local} do Floci: depois do {@code deactivate} e do
 * {@code endSessions} da porta, a renovação do token é recusada pelo provedor.
 * O BFF traduz essa recusa em sessão encerrada (o {@code invalid_grant} do
 * endereço de token vira {@code 401} e os cookies são apagados).
 *
 * <p>
 * WHY: o client do pool serve ao fluxo de código e não permite entrar com
 * senha, então o teste cria um client descartável que permite, entra pela
 * administração do pool e apaga os dois no fim. A renovação é conferida pela
 * API do pool e pelo endereço {@code /oauth2/token}, o que o BFF chama.
 *
 * <p>
 * NOTE: medido no Floci, o {@code AdminDisableUser} sozinho não recusa a
 * renovação; quem a recusa é o {@code AdminUserGlobalSignOut}. Na AWS a pessoa
 * desativada também é recusada, então a porta faz as duas coisas e o
 * {@code access} recusa a pessoa desativada a cada requisição (ADR 0033).
 */
@Tag("floci")
class FlociSessionRenewalTest {

  private static final URI TOKEN_ENDPOINT = URI
      .create("http://localhost:4566/cognito-idp/oauth2/token");
  private static final Duration PATIENCE = FlociCognito.PATIENCE;

  private final FlociCognito floci = new FlociCognito();
  private final String email = "probe-" + UUID.randomUUID()
      + "@example.test";
  private final String secret = "Aa1!" + UUID.randomUUID();
  private ExternalIdentity created;
  private String clientId;

  @AfterEach
  void deleteThePersonAndTheClient() {
    if (created != null) {
      floci.cognito.adminDeleteUser(AdminDeleteUserRequest.builder()
          .userPoolId(floci.poolId).username(created.subject()).build())
          .join();
    }
    if (clientId != null) {
      floci.cognito.deleteUserPoolClient(DeleteUserPoolClientRequest.builder()
          .userPoolId(floci.poolId).clientId(clientId).build()).join();
    }
  }

  @Test
  void refusesToRenewTheTokenOfADeactivatedPersonWhoseSessionsEnded()
      throws Exception {
    String refreshToken = signedInPerson();
    assertFalse(renewedBySdk(refreshToken).accessToken().isBlank());
    assertEquals(200, renewedAtTheTokenEndpoint(refreshToken).statusCode());

    await(floci.provider.deactivate(created));
    await(floci.provider.endSessions(created));

    CompletionException refused = assertThrows(CompletionException.class,
        () -> renewedBySdk(refreshToken));
    assertInstanceOf(NotAuthorizedException.class, refused.getCause());
    HttpResponse<String> response = renewedAtTheTokenEndpoint(refreshToken);
    assertEquals(400, response.statusCode());
    assertTrue(response.body().contains("invalid_grant"), response::body);
  }

  @Test
  void refusesSignInWhileDeactivatedAndAllowsItAfterReactivation() {
    signedInPerson();

    await(floci.provider.deactivate(created));
    CompletionException refused = assertThrows(CompletionException.class,
        this::signIn);
    assertInstanceOf(NotAuthorizedException.class, refused.getCause());

    await(floci.provider.reactivate(created));
    assertFalse(signIn().refreshToken().isBlank());
  }

  private String signedInPerson() {
    created = await(floci.provider.create(new Profile("Probe Floci", email)));
    clientId = floci.cognito
        .createUserPoolClient(CreateUserPoolClientRequest.builder()
            .userPoolId(floci.poolId)
            .clientName("probe-renewal-" + UUID.randomUUID())
            .generateSecret(false)
            .explicitAuthFlows(
                ExplicitAuthFlowsType.ALLOW_ADMIN_USER_PASSWORD_AUTH,
                ExplicitAuthFlowsType.ALLOW_REFRESH_TOKEN_AUTH)
            .build())
        .join().userPoolClient().clientId();
    floci.cognito.adminSetUserPassword(AdminSetUserPasswordRequest.builder()
        .userPoolId(floci.poolId).username(created.subject())
        .password(secret).permanent(true).build()).join();
    return signIn().refreshToken();
  }

  private AuthenticationResultType signIn() {
    return floci.cognito.adminInitiateAuth(AdminInitiateAuthRequest.builder()
        .userPoolId(floci.poolId).clientId(clientId)
        .authFlow(AuthFlowType.ADMIN_USER_PASSWORD_AUTH)
        .authParameters(
            Map.of("USERNAME", created.subject(), "PASSWORD", secret))
        .build()).join().authenticationResult();
  }

  private AuthenticationResultType renewedBySdk(String refreshToken) {
    return floci.cognito.adminInitiateAuth(AdminInitiateAuthRequest.builder()
        .userPoolId(floci.poolId).clientId(clientId)
        .authFlow(AuthFlowType.REFRESH_TOKEN_AUTH)
        .authParameters(Map.of("REFRESH_TOKEN", refreshToken)).build())
        .join().authenticationResult();
  }

  private HttpResponse<String> renewedAtTheTokenEndpoint(String refreshToken)
      throws Exception {
    String form = "grant_type=refresh_token&client_id=" + clientId
        + "&refresh_token="
        + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8);
    HttpRequest request = HttpRequest.newBuilder(TOKEN_ENDPOINT)
        .timeout(PATIENCE)
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(form)).build();
    return HttpClient.newHttpClient().send(request,
        HttpResponse.BodyHandlers.ofString());
  }
}
