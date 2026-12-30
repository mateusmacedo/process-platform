package dev.processplatform.process.adapters.out.persistence;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * O serviço gravando na tabela e no bucket do Floci, com os adaptadores de
 * verdade.
 *
 * <p>
 * NOTE: os fakes em memória são {@code @Mock} de cada {@code @QuarkusTest};
 * aqui eles saem da descoberta de beans, e o DynamoDB e o S3 voltam a ser os
 * do serviço. O endereço, as credenciais fictícias, a tabela e o bucket são
 * os fixos do ambiente local (o Floci em {@code localhost:4566}, a tabela que
 * o Terraform publica em {@code process/table/name} e o bucket de
 * {@code process/drafts-bucket/name}), para o teste nunca sair dele.
 */
public class FlociProfile implements QuarkusTestProfile {

  static final String TABLE = "process-platform-local-process";
  static final String BUCKET = "process-platform-local-process-drafts";
  private static final String ENDPOINT = "http://localhost:4566";
  private static final String FLOCI_CREDENTIAL = "test";
  private static final String FAKES = "InMemoryDefinitions,"
      + "InMemoryDraftDocuments,InMemoryVersions,InMemoryReceipts,"
      + "InMemoryConnections,InMemoryPartners,InMemorySampleSets";

  @Override
  public Map<String, String> getConfigOverrides() {
    return Map.ofEntries(Map.entry("process.table-name", TABLE),
        Map.entry("process.drafts-bucket", BUCKET),
        Map.entry("quarkus.dynamodb.endpoint-override", ENDPOINT),
        Map.entry("quarkus.dynamodb.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
            FLOCI_CREDENTIAL),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
            FLOCI_CREDENTIAL),
        Map.entry("quarkus.s3.endpoint-override", ENDPOINT),
        Map.entry("quarkus.s3.path-style-access", "true"),
        Map.entry("quarkus.s3.aws.credentials.type", "static"),
        Map.entry("quarkus.s3.aws.credentials.static-provider.access-key-id",
            FLOCI_CREDENTIAL),
        Map.entry(
            "quarkus.s3.aws.credentials.static-provider.secret-access-key",
            FLOCI_CREDENTIAL),
        Map.entry("quarkus.arc.exclude-types", FAKES));
  }
}
