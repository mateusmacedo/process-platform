package dev.processplatform.integration.floci;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserPoolDescriptionType;

/**
 * O pool {@code process-platform-local} do Floci, achado pelo nome: o
 * identificador muda a cada ambiente criado.
 */
final class FlociUserPool {

  private static final String NAME = "process-platform-local";
  private static final URI FLOCI = URI.create("http://localhost:4566");

  private FlociUserPool() {
  }

  /**
   * WHY: o Quarkus lê o perfil ao descobrir os testes, também no {@code test},
   * que exclui a tag e roda sem o Floci; fora do {@code flociTest}, o valor diz
   * como rodar, e nada consulta a rede.
   */
  static String id() {
    return Boolean.getBoolean("floci.available")
        ? findId()
        : "falta-o-floci-rode-pelo-flociTest";
  }

  private static String findId() {
    try (CognitoIdentityProviderAsyncClient cognito = client()) {
      List<UserPoolDescriptionType> pools = cognito
          .listUserPools(request -> request.maxResults(60)).join()
          .userPools();
      return pools.stream().filter(pool -> NAME.equals(pool.name()))
          .map(UserPoolDescriptionType::id).findFirst().orElseThrow();
    }
  }

  private static CognitoIdentityProviderAsyncClient client() {
    return CognitoIdentityProviderAsyncClient.builder()
        .endpointOverride(FLOCI).region(Region.US_EAST_1)
        .credentialsProvider(StaticCredentialsProvider
            .create(AwsBasicCredentials.create("test", "test")))
        .overrideConfiguration(ClientOverrideConfiguration.builder()
            .apiCallTimeout(Duration.ofSeconds(30)).build())
        .build();
  }
}
