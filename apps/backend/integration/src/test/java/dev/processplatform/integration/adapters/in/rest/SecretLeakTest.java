package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

/**
 * O segredo de assinatura sai uma vez, na criação. Nenhuma outra resposta, nem
 * o
 * que foi gravado na inscrição, nem o log o traz (ADR 0048).
 */
@QuarkusTest
@TestSecurity(user = "p-1")
@OidcSecurity(claims = {
    @Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class SecretLeakTest extends ResourceTestBase {

  private final List<String> logged = new ArrayList<>();
  private final Handler capture = new Handler() {
    @Override
    public void publish(LogRecord entry) {
      logged.add(entry.getMessage() + " " + entry.getThrown());
    }

    @Override
    public void flush() {
      throw new UnsupportedOperationException("a captura grava na hora");
    }

    @Override
    public void close() {
      logged.clear();
    }
  };

  @BeforeEach
  void captureLogs() {
    Logger.getLogger("").addHandler(capture);
  }

  @AfterEach
  void stopCapture() {
    Logger.getLogger("").removeHandler(capture);
  }

  /**
   * WHY: a captura precisa ver pelo menos uma linha, senão a asserção de que o
   * log
   * não tem o segredo passaria vazia. A falha da remoção gera a linha de erro.
   */
  @Test
  void aFailedSecretRemovalLogsItsFailureButNeverShowsTheSecret() {
    Response created = create("Financeiro", "key-1");
    created.then().statusCode(201);
    String secret = created.path("secret");
    String id = created.path("id");
    store.fake().failSecretRemove();

    Response removal = remove(id, "1", "key-2");

    removal.then().statusCode(500);
    assertFalse(removal.asString().contains(secret));
    assertFalse(logged.isEmpty(), "o erro da remoção precisa ir ao log");
    assertFalse(logged.stream().anyMatch(line -> line.contains(secret)));
    store.fake().stopFailing();
  }

  /** WHY: o segredo do app client sai só na criação, como o da assinatura. */
  @Test
  void theClientSecretShowsOnlyOnceAndNeverInAnyOtherResponseOrLog() {
    String inbound = WS + "/inbound-integrations";
    Response created = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-1")
        .body(Map.of("name", "Entrada", "kind", "SIGNAL_RUN", "enabled", true))
        .post(inbound);
    created.then().statusCode(201);
    String secret = created.path("clientSecret");
    String id = created.path("id");
    assertNotNull(secret);
    List<String> responses = List.of(
        given().get(inbound).asString(),
        given().contentType(ContentType.JSON)
            .header("Idempotency-Key", "in-key-1")
            .body(Map.of("name", "Entrada", "kind", "SIGNAL_RUN", "enabled",
                true))
            .post(inbound).asString(),
        given().contentType(ContentType.JSON)
            .header("If-Match", "\"1\"")
            .header("Idempotency-Key", "in-key-2")
            .body(Map.of("name", "Entrada", "enabled", false))
            .patch(inbound + "/" + id).asString(),
        given().get(inbound + "/" + id + "/receptions").asString());
    for (String response : responses) {
      assertFalse(response.contains(secret), response);
    }
    assertFalse(logged.stream().anyMatch(line -> line.contains(secret)));
  }

  @Test
  void theSecretShowsOnlyOnceAndNeverInAnyOtherResponseOrLog() {
    Response created = create("Financeiro", "key-1");
    created.then().statusCode(201);
    String secret = created.path("secret");
    String id = created.path("id");
    assertNotNull(secret);

    List<String> responses = List.of(
        given().get(WEBHOOKS).asString(),
        create("Financeiro", "key-1").asString(),
        change(id, "1", "key-2", "Novo").asString(),
        given().get(WEBHOOKS).asString());

    for (String response : responses) {
      assertFalse(response.contains(secret), response);
    }
    assertFalse(logged.stream().anyMatch(line -> line.contains(secret)));
    assertFalse(store.fake().subscription(Scenario.WORKSPACE,
        new WebhookId(id)).orElseThrow().toString().contains(secret));
  }
}
