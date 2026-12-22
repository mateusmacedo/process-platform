package dev.processplatform.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.ListObjectVersionsResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * O arquivo anexado gravado no bucket do Floci e lido de volta pelo serviço,
 * byte a byte, com o anexo e a contagem do cartão na tabela; o link, que não
 * grava arquivo; e a saída do anexo, que apaga o objeto.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociAttachmentsTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final List<String> PERMISSIONS = List.of("boards:read",
      "boards:create", "boards:update", "boards:delete");

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  DynamoDbAsyncClient dynamo;

  @Inject
  S3AsyncClient s3;

  private String workspace;

  @BeforeEach
  void useFreshWorkspace() {
    workspace = "w-floci-" + UUID.randomUUID();
    AccessClient.Me person = new AccessClient.Me("p-floci",
        List.of(new AccessClient.JoinedWorkspace(workspace, PERMISSIONS)));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(person));
  }

  @AfterEach
  void removeWhatTheTestWrote() {
    removeObjectVersions();
    Map<String, AttributeValue> prefix = Map.of(":prefix",
        AttributeValue.fromS("WS#" + workspace + "#"));
    for (Map<String, AttributeValue> item : scan(prefix)) {
      Map<String, AttributeValue> key = Map.of("pk", item.get("pk"), "sk",
          item.get("sk"));
      awaited(dynamo.deleteItem(
          delete -> delete.tableName(FlociProfile.TABLE).key(key)));
    }
  }

  @Test
  void storesTheFileInTheBucketAndReadsItBack() {
    String card = newCard();
    byte[] content = new byte[300 * 1024];
    new Random(17).nextBytes(content);

    String file = send("POST", "/cards/" + card + "/attachments",
        Map.of("name", "relatório.bin", "mediaType", "application/pdf",
            "content", Base64.getEncoder().encodeToString(content)),
        201).getString("id");
    String link = send("POST", "/cards/" + card + "/attachments/links",
        Map.of("name", "Contrato", "url", "https://exemplo.com/contrato"),
        201).getString("id");

    assertEquals(List.of(workspace + "/" + card + "/" + file), objectKeys());
    Response download = given().get("/v1/workspaces/" + workspace + "/cards/"
        + card + "/attachments/" + file + "/content");
    assertEquals(200, download.statusCode(), download.asString());
    assertArrayEquals(content, download.asByteArray());
    JsonPath listed = read("/cards/" + card + "/attachments");
    assertEquals(List.of(file, link), listed.getList("items.id"));
    assertEquals(Arrays.asList(300 * 1024, null),
        listed.getList("items.size"));
    assertEquals(2, read("/cards/" + card).getInt("attachmentCount"));
  }

  @Test
  void removesTheObjectWithTheAttachment() {
    String card = newCard();
    String file = send("POST", "/cards/" + card + "/attachments",
        Map.of("name", "nota.txt", "content",
            Base64.getEncoder()
                .encodeToString("nota".getBytes(StandardCharsets.UTF_8))),
        201).getString("id");

    send("DELETE", "/cards/" + card + "/attachments/" + file, Map.of(), 204);

    assertTrue(objectKeys().isEmpty());
    assertEquals(List.of(),
        read("/cards/" + card + "/attachments").getList("items"));
    assertEquals(0, read("/cards/" + card).getInt("attachmentCount"));
    send("DELETE", "/cards/" + card + "/attachments/" + file, Map.of(), 404);
  }

  private String newCard() {
    String board = send("POST", "/boards", Map.of("name", "Anexos"), 201)
        .getString("id");
    String column = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    return send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", column, "title", "Cartão com anexos"), 201)
        .getString("id");
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected) {
    var request = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", UUID.randomUUID().toString());
    if (!body.isEmpty()) {
      request = request.body(body);
    }
    Response response = request.request(method,
        "/v1/workspaces/" + workspace + path);
    assertEquals(expected, response.statusCode(), response.asString());
    return response.asString().isEmpty()
        ? new JsonPath("{}")
        : response.jsonPath();
  }

  private JsonPath read(String path) {
    Response response = given().get("/v1/workspaces/" + workspace + path);
    assertEquals(200, response.statusCode(), response.asString());
    return response.jsonPath();
  }

  private List<String> objectKeys() {
    ListObjectsV2Response page = awaited(s3.listObjectsV2(
        list -> list.bucket(FlociProfile.BUCKET).prefix(workspace + "/")));
    return page.contents().stream().map(S3Object::key).toList();
  }

  /**
   * WHY: o bucket é versionado; apagar só o objeto deixaria a versão antiga e
   * o marcador de exclusão no bucket do Floci.
   */
  private void removeObjectVersions() {
    ListObjectVersionsResponse versions = awaited(s3.listObjectVersions(
        list -> list.bucket(FlociProfile.BUCKET).prefix(workspace + "/")));
    List<String[]> keys = new ArrayList<>();
    versions.versions().forEach(
        version -> keys.add(new String[]{version.key(), version.versionId()}));
    versions.deleteMarkers().forEach(
        marker -> keys.add(new String[]{marker.key(), marker.versionId()}));
    for (String[] key : keys) {
      awaited(s3.deleteObject(delete -> delete.bucket(FlociProfile.BUCKET)
          .key(key[0]).versionId(key[1])));
    }
  }

  private List<Map<String, AttributeValue>> scan(
      Map<String, AttributeValue> values) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    Map<String, AttributeValue> start = null;
    do {
      ScanRequest request = ScanRequest.builder()
          .tableName(FlociProfile.TABLE)
          .filterExpression("begins_with(pk, :prefix)")
          .expressionAttributeValues(values).exclusiveStartKey(start)
          .consistentRead(true).build();
      ScanResponse page = awaited(dynamo.scan(request));
      items.addAll(page.items());
      start = page.hasLastEvaluatedKey() && !page.lastEvaluatedKey().isEmpty()
          ? page.lastEvaluatedKey()
          : null;
    } while (start != null);
    return items;
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }
}
