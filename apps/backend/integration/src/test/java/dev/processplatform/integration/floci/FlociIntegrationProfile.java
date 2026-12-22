package dev.processplatform.integration.floci;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Aponta o DynamoDB e o Cognito para o Floci, com credenciais fictícias, e põe
 * a tabela e o pool do stage local. O Dev Services fica desligado: o Floci é o
 * único emulador do repositório.
 */
public class FlociIntegrationProfile implements QuarkusTestProfile {

  private static final String FLOCI = "http://localhost:4566";
  private static final String CREDENTIAL = "test";
  private static final String REGION = "us-east-1";

  @Override
  public Map<String, String> getConfigOverrides() {
    return Map.ofEntries(
        Map.entry("quarkus.dynamodb.endpoint-override", FLOCI),
        Map.entry("quarkus.dynamodb.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
            CREDENTIAL),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
            CREDENTIAL),
        Map.entry("quarkus.cognito-user-pools.endpoint-override", FLOCI),
        Map.entry("quarkus.cognito-user-pools.aws.region", REGION),
        Map.entry("quarkus.cognito-user-pools.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.cognito-user-pools.aws.credentials.static-provider.access-key-id",
            CREDENTIAL),
        Map.entry(
            "quarkus.cognito-user-pools.aws.credentials.static-provider.secret-access-key",
            CREDENTIAL),
        Map.entry("integration.table-name",
            "process-platform-local-integration"),
        Map.entry("integration.identity.user-pool-id", FlociUserPool.id()),
        Map.entry("integration.webhooks.secret-prefix",
            "process-platform/local/integration/webhooks/"),
        Map.entry("integration.webhooks.plain-http", "true"));
  }
}
