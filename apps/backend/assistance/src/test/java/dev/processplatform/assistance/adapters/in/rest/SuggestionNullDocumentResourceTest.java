package dev.processplatform.assistance.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

/** O {@code document} nulo escrito no JSON repete o pedido sem o campo. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SuggestionNullDocumentResourceTest extends ApiTestBase {

  @Test
  void answersTheSameSuggestionWhenTheRepetitionOmitsTheNullDocument()
      throws JsonProcessingException {
    Map<String, Object> written = new HashMap<>(request(TEXT));
    written.put("document", null);

    String first = accepted("key-1", written);
    String repeated = accepted("key-1", request(TEXT));

    assertEquals(first, repeated);
    assertEquals(1, store.data().count());
  }

  private static String accepted(String key, Map<String, Object> body)
      throws JsonProcessingException {
    return keyed(key).contentType(ContentType.JSON)
        .body(new ObjectMapper().writeValueAsString(body)).post(SUGGESTIONS)
        .then().statusCode(202).extract().path("id");
  }
}
