package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.is;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.run.adapters.out.persistence.MigrationFakes;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class MigrationPlansResourceTest extends ResourceTestBase {

  private static final String PLANS = RUNS.replace("/runs", "/migration-plans");
  private static final String PLAN_ID = "plan-1";
  private static final ProcessRef FROM = new ProcessRef("p-buy", 1);
  private static final ProcessRef TO = new ProcessRef("p-buy", 2);
  private static final String CREATE = "{\"processId\":\"p-buy\","
      + "\"fromVersion\":1,\"toVersion\":2}";

  @Inject
  MigrationFakes.Plans plans;

  @Inject
  MigrationFakes.Graphs graphs;

  @BeforeEach
  void versionsAndPermission() {
    plans.clear();
    Graph graph = Graph.of(List.of(Node.of("t1", NodeKind.TASK, "Tarefa")),
        List.of());
    graphs.put(FROM, graph);
    graphs.put(TO, graph);
    grant(List.of("executions:migrate"));
  }

  private void savedPlan() {
    Graph graph = Graph.of(List.of(Node.of("t1", NodeKind.TASK, "Tarefa")),
        List.of());
    plans.save(WORKSPACE, MigrationPlan.create(new MigrationPlanId(PLAN_ID),
        WORKSPACE, FROM, TO, graph, graph, Actor.system(), STARTED))
        .await().indefinitely();
  }

  private static String newKey() {
    return UUID.randomUUID().toString();
  }

  private static Response create(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(PLANS);
  }

  private static Response replaceMap(String key, Map<String, String> map) {
    return given().header("Idempotency-Key", key).header("If-Match", "\"0\"")
        .contentType(ContentType.JSON).body(Map.of("nodeMap", map)).when()
        .patch(PLANS + "/" + PLAN_ID);
  }

  @Test
  void createsThePlanAndAnswersWithLocationAndRevisionEtag() {
    given().header("Idempotency-Key", newKey())
        .contentType(ContentType.JSON).body(CREATE).when().post(PLANS)
        .then().statusCode(201)
        .header("ETag", "\"0\"")
        .body("processId", is("p-buy"))
        .body("fromVersion", is(1))
        .body("toVersion", is(2))
        .body("nodeMap.t1", is("t1"));
  }

  @Test
  void refusesToCreateWithoutTheMigratePermission() {
    grant(List.of("executions:read"));

    given().header("Idempotency-Key", newKey())
        .contentType(ContentType.JSON).body(CREATE).when().post(PLANS)
        .then().statusCode(403);
  }

  @Test
  void replacingTheMapWithoutIfMatchNeedsAPreconditionAnswer() {
    savedPlan();

    given().header("Idempotency-Key", newKey())
        .contentType(ContentType.JSON)
        .body(Map.of("nodeMap", Map.of("t1", "t1"))).when()
        .patch(PLANS + "/" + PLAN_ID)
        .then().statusCode(428)
        .body("error.code", is("precondition_required"));
  }

  @Test
  void replacingTheMapWithAStaleRevisionIsRefused() {
    savedPlan();

    given().header("Idempotency-Key", newKey())
        .contentType(ContentType.JSON).header("If-Match", "\"7\"")
        .body(Map.of("nodeMap", Map.of("t1", "t1"))).when()
        .patch(PLANS + "/" + PLAN_ID)
        .then().statusCode(412)
        .body("error.code", is("migration_plan_stale"));
  }

  @Test
  void replacingTheMapWithTheReadRevisionAdvancesIt() {
    savedPlan();

    given().header("Idempotency-Key", newKey())
        .contentType(ContentType.JSON).header("If-Match", "\"0\"")
        .body(Map.of("nodeMap", Map.of("t1", "t1"))).when()
        .patch(PLANS + "/" + PLAN_ID)
        .then().statusCode(200)
        .header("ETag", "\"1\"");
  }

  @Test
  void refusesAMapWithAnUnknownNode() {
    savedPlan();

    given().header("Idempotency-Key", newKey())
        .contentType(ContentType.JSON).header("If-Match", "\"0\"")
        .body(Map.of("nodeMap", Map.of("nao-existe", "t1"))).when()
        .patch(PLANS + "/" + PLAN_ID)
        .then().statusCode(422)
        .body("error.code", is("migration_plan_invalid"));
  }

  @Test
  void refusesToCreateOrReplaceWithoutTheIdempotencyKey() {
    savedPlan();

    given().contentType(ContentType.JSON).body(CREATE).when().post(PLANS)
        .then().statusCode(400).body("error.code", is("invalid_input"));
    given().header("If-Match", "\"0\"").contentType(ContentType.JSON)
        .body(Map.of("nodeMap", Map.of("t1", "t1"))).when()
        .patch(PLANS + "/" + PLAN_ID)
        .then().statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void aRepeatedCreationAnswersTheFirstPlan() {
    String key = newKey();
    String first = create(key, CREATE).then().statusCode(201).extract()
        .path("id");

    create(key, CREATE).then().statusCode(201)
        .header("ETag", "\"0\"")
        .body("id", is(first));
  }

  @Test
  void theSameKeyToCreateAnotherPlanIsRefused() {
    String key = newKey();
    create(key, CREATE).then().statusCode(201);

    create(key, "{\"processId\":\"p-buy\",\"fromVersion\":2,"
        + "\"toVersion\":1}").then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void aRepeatedMapReplacementAnswersTheFirstResult() {
    savedPlan();
    String key = newKey();
    replaceMap(key, Map.of("t1", "t1")).then().statusCode(200)
        .header("ETag", "\"1\"");

    replaceMap(key, Map.of("t1", "t1")).then().statusCode(200)
        .header("ETag", "\"1\"");
  }

  @Test
  void theSameKeyWithAnotherMapIsRefused() {
    savedPlan();
    String key = newKey();
    replaceMap(key, Map.of("t1", "t1")).then().statusCode(200);

    replaceMap(key, Map.of()).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void logsAndMeasuresTheRecognisedRepetition() {
    String key = newKey();
    create(key, CREATE).then().statusCode(201);
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      create(key, CREATE).then().statusCode(201);

      List<String> replayed = measures.of("ReplayedRequests");
      assertEquals(1, replayed.size());
      assertFalse(replayed.getFirst().contains(key), replayed.getFirst());
      assertTrue(log.text().contains("Request replayed operation="),
          log.text());
      assertTrue(log.text().contains("createMigrationPlan"), log.text());
      assertFalse(log.text().contains(key) || log.text().contains("p-buy"),
          log.text());
    } finally {
      log.stop();
    }
  }

  @Test
  void neitherLogsNorMeasuresTheFirstRequest() {
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      create(newKey(), CREATE).then().statusCode(201);
      log.mark("captured");

      assertTrue(measures.of("ReplayedRequests").isEmpty());
      assertFalse(log.text().contains("Request replayed"), log.text());
      assertTrue(log.text().contains("captured"), log.text());
    } finally {
      log.stop();
    }
  }

  @Test
  void logsAndMeasuresTheRepeatedMapReplacement() {
    savedPlan();
    String key = newKey();
    replaceMap(key, Map.of("t1", "t1")).then().statusCode(200);
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      replaceMap(key, Map.of("t1", "t1")).then().statusCode(200);

      assertEquals(1, measures.of("ReplayedRequests").size());
      assertTrue(log.text().contains("Request replayed operation="),
          log.text());
      assertTrue(log.text().contains("replaceMigrationNodeMap"), log.text());
    } finally {
      log.stop();
    }
  }
}
