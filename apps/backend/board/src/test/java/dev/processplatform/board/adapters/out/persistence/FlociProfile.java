package dev.processplatform.board.adapters.out.persistence;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * O serviço gravando na tabela do Floci, com os adaptadores de verdade.
 *
 * <p>
 * NOTE: os fakes em memória são {@code @Mock} de cada {@code @QuarkusTest};
 * aqui eles saem da descoberta de beans, e o DynamoDB e o S3 voltam a ser os
 * do serviço. O endereço, as credenciais fictícias, a tabela e o bucket são
 * os fixos do ambiente local (o Floci em {@code localhost:4566}, a tabela que
 * o Terraform publica em {@code board/table/name} e o bucket de
 * {@code board/attachments-bucket/name}), para o teste nunca sair dele.
 */
public class FlociProfile implements QuarkusTestProfile {

  static final String TABLE = "process-platform-local-board";
  static final String BUCKET = "process-platform-local-board-attachments";
  private static final String ENDPOINT = "http://localhost:4566";
  private static final String FLOCI_CREDENTIAL = "test";
  private static final String FAKES = "InMemoryBoards,InMemoryColumns,"
      + "InMemoryCardTypes,InMemoryCards,InMemoryReceipts,InMemoryComments,"
      + "InMemoryAttachments,InMemoryAttachmentFiles,"
      + "InMemoryCardActivities,InMemoryBindings,InMemoryCapacityWaits,"
      + "InMemoryAutomations,InMemoryStartOccurrences";

  @Override
  public Map<String, String> getConfigOverrides() {
    return Map.ofEntries(Map.entry("board.table-name", TABLE),
        Map.entry("board.attachments-bucket", BUCKET),
        Map.entry("quarkus.dynamodb.endpoint-override", ENDPOINT),
        Map.entry("quarkus.dynamodb.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
            FLOCI_CREDENTIAL),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
            FLOCI_CREDENTIAL),
        Map.entry("quarkus.dynamodb.interceptors",
            TransactionMeter.class.getName()),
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
