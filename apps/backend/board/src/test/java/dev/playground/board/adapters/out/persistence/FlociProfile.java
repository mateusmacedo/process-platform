package dev.playground.board.adapters.out.persistence;

import io.quarkus.test.junit.QuarkusTestProfile;
import java.util.Map;

/**
 * O serviço gravando na tabela do Floci, com os adaptadores de verdade.
 *
 * <p>
 * NOTE: os fakes em memória são {@code @Mock} de todo {@code @QuarkusTest};
 * aqui eles saem da descoberta de beans, e o DynamoDB volta a ser o do
 * serviço. O endereço, as credenciais fictícias e a tabela são os fixos do
 * ambiente local (o Floci em {@code localhost:4566} e a tabela que o
 * Terraform publica em {@code board/table/name}), para o teste nunca sair
 * dele.
 */
public class FlociProfile implements QuarkusTestProfile {

  static final String TABLE = "playground-local-board";
  private static final String ENDPOINT = "http://localhost:4566";
  private static final String FLOCI_CREDENTIAL = "test";
  private static final String FAKES = "InMemoryBoards,InMemoryColumns,"
      + "InMemoryCardTypes,InMemoryCards,InMemoryReceipts,InMemoryComments";

  @Override
  public Map<String, String> getConfigOverrides() {
    return Map.of("board.table-name", TABLE,
        "quarkus.dynamodb.endpoint-override", ENDPOINT,
        "quarkus.dynamodb.aws.credentials.type", "static",
        "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
        FLOCI_CREDENTIAL,
        "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
        FLOCI_CREDENTIAL, "quarkus.dynamodb.interceptors",
        TransactionMeter.class.getName(), "quarkus.arc.exclude-types", FAKES);
  }
}
