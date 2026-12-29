package dev.processplatform.access.adapters.out.identity;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserPoolDescriptionType;

/**
 * O pool {@code process-platform-local} do Floci e o adaptador sobre ele, para
 * os testes de integração que não implantam nada: o cliente do SDK é o do
 * teste, e a porta é o adaptador de verdade.
 */
public final class FlociCognito {

  public static final String ISSUER = "https://issuer.test/pool";
  public static final Duration PATIENCE = Duration.ofSeconds(30);

  private static final String POOL_NAME = "process-platform-local";
  private static final String GROUP = "platform-admins";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final StaticCredentialsProvider FAKE = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));

  public final CognitoIdentityProviderAsyncClient cognito = CognitoIdentityProviderAsyncClient
      .builder().endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE)
      .overrideConfiguration(ClientOverrideConfiguration.builder()
          .apiCallAttemptTimeout(Duration.ofSeconds(10))
          .apiCallTimeout(PATIENCE).build())
      .build();
  public final String poolId = poolId();
  public final CognitoIdentityAdministration provider = new CognitoIdentityAdministration(
      cognito, new Pool(poolId), accessConfig());

  public static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  public static AccessError assertFails(Uni<?> pending) {
    return assertThrows(AccessError.class, () -> await(pending));
  }

  private String poolId() {
    List<UserPoolDescriptionType> pools = cognito
        .listUserPools(request -> request.maxResults(60)).join()
        .userPools();
    return pools.stream().filter(pool -> POOL_NAME.equals(pool.name()))
        .map(UserPoolDescriptionType::id).findFirst().orElseThrow();
  }

  private static AccessConfig accessConfig() {
    AccessConfig config = mock(AccessConfig.class);
    when(config.platformAdminGroup()).thenReturn(GROUP);
    return config;
  }

  private record Pool(String userPoolId) implements IdentityProviderConfig {

    @Override
    public String issuer() {
      return ISSUER;
    }
  }
}
