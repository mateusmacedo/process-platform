package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import io.restassured.http.ContentType;
import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/**
 * A mensagem que vai para a fila leva só identificadores, e o texto da pessoa
 * não sai na fila, no log nem na medida.
 */
@QuarkusTest
@TestProfile(SuggestionMessageTest.RealQueue.class)
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SuggestionMessageTest extends ApiTestBase {

  private static final String MARK = "marca-do-texto-da-pessoa";

  @Test
  void sendsOnlyTheIdentifiersAndKeepsTheTextOutOfTheLogs()
      throws IOException {
    try (CapturedLines lines = CapturedLines.of("");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      String id = create("key-1", MARK).then().statusCode(202).extract()
          .path("id");

      List<String> sent = sent();
      assertEquals(1, sent.size());
      JsonNode message = new ObjectMapper().readTree(sent.get(0));
      List<String> fields = new ArrayList<>();
      message.fieldNames().forEachRemaining(fields::add);
      assertTrue(Set.of("type", "workspaceId", "suggestionId", "traceparent")
          .containsAll(fields), fields::toString);
      assertEquals("assistance.suggestion-requested.v1",
          message.path("type").asText());
      assertEquals("w-1", message.path("workspaceId").asText());
      assertEquals(id, message.path("suggestionId").asText());
      assertFalse(sent.get(0).contains(MARK));
      assertEquals(List.of(), lines.containing(MARK));
      assertEquals(List.of(), measures.containing(MARK));
    }
  }

  @Test
  void keepsTheAccessTokenOutOfTheQueueTheStoreAndTheLogs() {
    String token = ConfigProvider.getConfig().getValue(SignedAccessToken.VALUE,
        String.class);
    try (CapturedLines lines = CapturedLines.of("");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      String id = keyed("key-1")
          .header("Authorization", "Bearer " + token)
          .contentType(ContentType.JSON).body(request(TEXT))
          .post(SUGGESTIONS).then().statusCode(202).extract().path("id");

      assertFalse(sent().toString().contains(token));
      assertFalse(store.data()
          .stored(Scenario.WORKSPACE, new SuggestionId(id)).toString()
          .contains(token));
      assertEquals(List.of(), lines.containing(token));
      assertEquals(List.of(), measures.containing(token));
    }
  }

  private static List<String> sent() {
    String endpoint = ConfigProvider.getConfig()
        .getValue("quarkus.sqs.endpoint-override", String.class);
    return given().get(endpoint + "/sent").jsonPath().getList("$",
        String.class);
  }

  /** Tira o dublê da fila, para o envio passar pelo adaptador do SQS. */
  public static class RealQueue implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      String endpoint = FakeSqs.serve();
      Map<String, String> config = new HashMap<>(SignedAccessToken.config());
      config.putAll(Map.of("quarkus.sqs.endpoint-override", endpoint,
          "quarkus.sqs.devservices.enabled", "false",
          "quarkus.sqs.aws.credentials.type", "static",
          "quarkus.sqs.aws.credentials.static-provider.access-key-id", "test",
          "quarkus.sqs.aws.credentials.static-provider.secret-access-key",
          "test", "assistance.suggestions-queue-url",
          endpoint + "/000000000000/suggestions",
          "quarkus.arc.exclude-types", StubQueue.class.getName()));
      return config;
    }
  }
}
