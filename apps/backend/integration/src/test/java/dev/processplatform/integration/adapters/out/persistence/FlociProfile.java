package dev.processplatform.integration.adapters.out.persistence;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Aponta o DynamoDB e o Secrets Manager para o Floci, com credenciais
 * fictícias,
 * e tira o fake em memória da descoberta de beans. A tabela e o prefixo são os
 * que
 * a camada de dados publica no SSM do stage local.
 */
public class FlociProfile implements QuarkusTestProfile {

  private static final String FLOCI = "http://localhost:4566";
  private static final String CREDENTIAL = "test";

  @Override
  public Map<String, String> getConfigOverrides() {
    return Map.ofEntries(
        Map.entry("quarkus.dynamodb.endpoint-override", FLOCI),
        Map.entry("quarkus.secretsmanager.endpoint-override", FLOCI),
        Map.entry("quarkus.dynamodb.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
            CREDENTIAL),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
            CREDENTIAL),
        Map.entry("quarkus.secretsmanager.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.secretsmanager.aws.credentials.static-provider.access-key-id",
            CREDENTIAL),
        Map.entry(
            "quarkus.secretsmanager.aws.credentials.static-provider.secret-access-key",
            CREDENTIAL),
        Map.entry("integration.table-name",
            "process-platform-local-integration"),
        Map.entry("integration.webhooks.secret-prefix",
            "process-platform/local/integration/webhooks/"),
        Map.entry("integration.webhooks.plain-http", "true"),
        Map.entry("quarkus.arc.exclude-types",
            "dev.processplatform.integration.adapters.in.rest.InMemoryWebhookStore"));
  }
}
