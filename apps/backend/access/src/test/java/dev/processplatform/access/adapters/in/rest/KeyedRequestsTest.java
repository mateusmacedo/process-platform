package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.processplatform.access.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.restassured.filter.Filter;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestSecurity(user = "sub-root", roles = "platform-admins")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-root")})
class KeyedRequestsTest {

  private final String key = "key-" + UUID.randomUUID();
  private final String name = AccessSeeds.uniqueName("Compras");

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryReceipts receipts;

  @BeforeEach
  void knowTheSignedInPersonAtTheProvider() {
    RestAssured.filters(new CurrentRevisions(seeds));
    seeds.atTheProvider("sub-root", "Root", "");
  }

  @AfterEach
  void forgetInjectedFailures() {
    receipts.reset();
  }

  @Test
  void acceptsAWriteThatCarriesTheKeyWithTheSameAnswer() {
    create(key, name).statusCode(201).body("name", is(name));
  }

  @Test
  void addsAKeyToTheWritesOfTheOtherTests() {
    AtomicBoolean keyed = new AtomicBoolean();
    Filter probe = (request, response, context) -> {
      keyed.set(request.getHeaders().hasHeaderWithName(IdempotencyKeys.HEADER));
      return context.next(request, response);
    };

    given().filter(probe).contentType(ContentType.JSON)
        .body(Map.of("name", name)).when().post("/workspaces").then()
        .statusCode(201);

    assertTrue(keyed.get());
  }

  @Test
  void answersTheFirstResultWhenTheCreationIsRepeated() {
    String first = create(key, name).statusCode(201).extract().path("id");

    create(key, name).statusCode(201).body("id", is(first));
  }

  @Test
  void answersTheDeletionAgainInsteadOfNotFound() {
    String workspace = create(key, name).extract().path("id");
    String deletion = "key-" + UUID.randomUUID();
    delete(workspace, deletion).statusCode(204);

    delete(workspace, deletion).statusCode(204);
  }

  @Test
  void refusesTheSameKeyWithAnotherBody() {
    create(key, name).statusCode(201);

    create(key, AccessSeeds.uniqueName("Vendas")).statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void refusesAWriteWithoutTheKey() {
    given().noFiltersOfType(IdempotencyKeys.Header.class)
        .contentType(ContentType.JSON).body(Map.of("name", name)).when()
        .post("/workspaces").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAKeyLongerThanTheLimit() {
    create("k".repeat(129), name).statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void answersConflictWhileTheSameRequestIsStillRunning() {
    receipts.contendNext();

    create(key, name).statusCode(409).body("error.code", is("conflict"));
  }

  @Test
  void logsAndMeasuresTheRecognisedRepetition() {
    create(key, name).statusCode(201);

    try (CapturedLog log = CapturedLog.ofTheService();
        MeasureLines measures = MeasureLines.capture()) {
      create(key, name).statusCode(201);

      assertLogged(log, "Request replayed operation=");
      assertEquals(1, measures.of("ReplayedRequests").size());
      assertKeepsOut(log, measures.of("ReplayedRequests"));
    }
  }

  @Test
  void logsAndMeasuresTheRefusedKeyReuse() {
    create(key, name).statusCode(201);

    try (CapturedLog log = CapturedLog.ofTheService();
        MeasureLines measures = MeasureLines.capture()) {
      create(key, name + " bis").statusCode(409);

      List<String> refusals = measures.of("RequestRefusals");
      assertEquals(1, refusals.size());
      assertTrue(
          refusals.getFirst().contains("\"code\":\"idempotency_key_reused\""),
          refusals.getFirst());
      assertKeepsOut(log, refusals);
    }
  }

  @Test
  void logsAndMeasuresTheRequestStillInProgress() {
    receipts.contendNext();

    try (CapturedLog log = CapturedLog.ofTheService();
        MeasureLines measures = MeasureLines.capture()) {
      create(key, name);

      assertLogged(log, "Request in progress operation=");
      assertEquals(1, measures.of("RequestsInProgress").size());
      assertKeepsOut(log, measures.of("RequestsInProgress"));
    }
  }

  private static ValidatableResponse create(String key, String name) {
    return given().header(IdempotencyKeys.HEADER, key)
        .contentType(ContentType.JSON).body(Map.of("name", name)).when()
        .post("/workspaces").then();
  }

  private static ValidatableResponse delete(String workspace, String key) {
    return given().header(IdempotencyKeys.HEADER, key).when()
        .delete("/workspaces/" + workspace).then();
  }

  private static void assertLogged(CapturedLog log, String start) {
    assertTrue(log.lines().stream()
        .anyMatch(line -> line.getFormattedMessage().startsWith(start)
            && line.getLevel().getName().equals("INFO")),
        "expected an INFO line starting with " + start);
  }

  private void assertKeepsOut(CapturedLog log, List<String> measures) {
    log.lines().forEach(line -> assertHidden(line.getFormattedMessage()));
    measures.forEach(this::assertHidden);
  }

  private void assertHidden(String text) {
    assertFalse(text.contains(key) || text.contains(name), text);
  }
}
