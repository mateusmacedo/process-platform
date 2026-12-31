package dev.processplatform.assistance.consumer.evaluation;

import java.net.URI;
import java.util.Set;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.nio.netty.NettyNioAsyncHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;

/**
 * O Secrets Manager do Floci desta máquina, com as credenciais fictícias. Outro
 * endereço é recusado: a avaliação nunca fala com uma conta real.
 */
final class FlociSecrets {

  private static final String DEFAULT_ENDPOINT = "http://localhost:4566";
  private static final Set<String> THIS_MACHINE = Set.of("localhost",
      "127.0.0.1");

  private FlociSecrets() {
  }

  static URI endpoint(String configured) {
    URI endpoint = URI.create(
        configured == null || configured.isBlank()
            ? DEFAULT_ENDPOINT
            : configured);
    if (endpoint.getHost() == null
        || !THIS_MACHINE.contains(endpoint.getHost())) {
      throw new IllegalStateException(
          "a avaliação só lê a chave do Floci desta máquina");
    }
    return endpoint;
  }

  static SecretsManagerAsyncClient client(String configured) {
    return SecretsManagerAsyncClient.builder()
        .endpointOverride(endpoint(configured))
        .region(Region.US_EAST_1)
        .credentialsProvider(StaticCredentialsProvider
            .create(AwsBasicCredentials.create("test", "test")))
        .httpClientBuilder(NettyNioAsyncHttpClient.builder())
        .build();
  }
}
