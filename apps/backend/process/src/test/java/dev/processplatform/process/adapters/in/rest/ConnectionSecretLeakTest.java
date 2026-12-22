package dev.processplatform.process.adapters.in.rest;

import static dev.processplatform.process.adapters.in.rest.ConnectionsResourceTest.CONNECTIONS;
import static dev.processplatform.process.adapters.in.rest.ConnectionsResourceTest.TOKEN;
import static dev.processplatform.process.adapters.in.rest.ConnectionsResourceTest.authenticated;
import static dev.processplatform.process.adapters.in.rest.ConnectionsResourceTest.patch;
import static dev.processplatform.process.adapters.in.rest.ConnectionsResourceTest.post;
import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.logging.Formatter;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.StreamHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;

/**
 * O segredo de uma conexão não sai em nenhuma resposta nem em nenhuma linha de
 * log, inclusive quando o cofre falha e o pedido vira erro interno (ADR 0044).
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ConnectionSecretLeakTest extends ResourceTestBase {

  private static final String REPLACEMENT = "Bearer outro-s3cr3t";
  private static final List<String> SECRETS = List.of(TOKEN, REPLACEMENT);

  private final ByteArrayOutputStream logged = new ByteArrayOutputStream();
  private final StreamHandler capture = new StreamHandler(logged,
      new Formatter() {

        @Override
        public String format(LogRecord entry) {
          return textOf(entry) + System.lineSeparator();
        }
      });

  @BeforeEach
  void captureTheLogs() {
    List<String> managing = new ArrayList<>(ALL);
    managing.add("workspace:manage");
    grant(managing);
    Logger.getLogger("").addHandler(capture);
  }

  @AfterEach
  void stopCapturing() {
    Logger.getLogger("").removeHandler(capture);
  }

  /** A mensagem crua, os parâmetros e a pilha inteira da falha, se houver. */
  private static String textOf(LogRecord entry) {
    StringWriter text = new StringWriter();
    text.append(entry.getMessage()).append(' ')
        .append(Arrays.deepToString(entry.getParameters()));
    if (entry.getThrown() != null) {
      entry.getThrown().printStackTrace(new PrintWriter(text));
    }
    return text.toString();
  }

  @Test
  void neverAnswersNorLogsTheSecret() {
    List<String> answers = new ArrayList<>();
    Response created = post(authenticated("Pedidos"));
    String id = created.path("connectionId");
    answers.add(created.asString());
    answers.add(given().get(CONNECTIONS + "/" + id).asString());
    answers.add(given().get(CONNECTIONS).asString());
    answers.add(patch(id, Map.of("secret", REPLACEMENT)).asString());
    answers.add(post(authenticated("pedidos")).asString());
    secrets.failNextStore(new IllegalStateException("cofre fora do ar"));
    Response failed = post(authenticated("Clientes"));
    answers.add(failed.asString());

    capture.flush();
    String log = logged.toString(StandardCharsets.UTF_8);

    assertEquals(500, failed.statusCode());
    assertTrue(log.contains("cofre fora do ar"),
        "a captura do log precisa ver a falha do cofre");
    for (String secret : SECRETS) {
      for (String answer : answers) {
        assertFalse(answer.contains(secret), answer);
      }
      assertFalse(log.contains(secret), log);
    }
  }
}
