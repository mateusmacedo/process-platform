package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.adapters.out.persistence.MigrationFakes;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class MigrationBatchesResourceTest extends ResourceTestBase {

  private static final String PLAN_BATCHES = RUNS.replace("/runs",
      "/migration-plans/plan-1/batches");
  private static final String BATCHES = RUNS.replace("/runs",
      "/migration-batches");
  private static final String START = "{\"analysisId\":\"an-1\","
      + "\"runIds\":[\"r-1\",\"r-2\"]}";

  @Inject
  MigrationFakes.Plans plans;

  @Inject
  MigrationFakes.Analyses analyses;

  @Inject
  MigrationFakes.Batches batches;

  @Inject
  MigrationFakes.Records records;

  @Inject
  MigrationFakes.Requests requests;

  @BeforeEach
  void readyAnalysisAndPermission() {
    plans.clear();
    analyses.clear();
    batches.clear();
    records.clear();
    requests.clear();
    Graph graph = Graph.of(List.of(Node.of("t1", NodeKind.TASK, "Tarefa")),
        List.of());
    ProcessRef from = new ProcessRef("p-buy", 1);
    ProcessRef to = new ProcessRef("p-buy", 2);
    plans.save(WORKSPACE, MigrationPlan.create(new MigrationPlanId("plan-1"),
        WORKSPACE, from, to, graph, graph, Actor.system(), STARTED))
        .await().indefinitely();
    analyses.save(WORKSPACE, done("an-1")).await().indefinitely();
    grant(List.of("executions:migrate"));
  }

  private static MigrationAnalysis done(String id) {
    return new MigrationAnalysis(new MigrationAnalysisId(id),
        new MigrationPlanId("plan-1"), MigrationAnalysis.Status.DONE,
        List.of(
            new MigrationAnalysis.Entry(new RunId("r-1"), Revision.unsaved(),
                new RunMigrationVerdict.Migratable(new ResumeEntry("step-in",
                    "act-1", 1, List.of(), Map.of(), Map.of(), null, null,
                    null), List.of(), List.of())),
            new MigrationAnalysis.Entry(new RunId("r-2"), Revision.unsaved(),
                new RunMigrationVerdict.NotMigratable(List.of()))),
        Revision.unsaved(), STARTED);
  }

  private static io.restassured.response.Response start(String key,
      String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when()
        .post(PLAN_BATCHES);
  }

  @Test
  void startsTheBatchAndAnswersAcceptedWithEveryRunPending() {
    start("k-1", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}").then()
        .statusCode(202)
        .body("planId", is("plan-1"))
        .body("items[0].runId", is("r-1"))
        .body("items[0].status", is("PENDING"))
        .body("report.pending", is(1));
  }

  @Test
  void refusesARunTheAnalysisDidNotMarkAsMigratable() {
    start("k-2", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-2\"]}").then()
        .statusCode(409)
        .body("error.code", is("run_not_migratable"));
  }

  @Test
  void theSameKeyAndRunsAnswersTheSameBatch() {
    String first = start("k-3",
        "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}")
        .then().statusCode(202).extract().path("id");

    start("k-3", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}").then()
        .statusCode(202).body("id", is(first));
  }

  @Test
  void theSameKeyWithOtherRunsIsRefused() {
    start("k-4", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}").then()
        .statusCode(202);

    start("k-4", START).then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void readsTheBatchWithTheStateOfEachItem() {
    String id = start("k-5", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}")
        .then().statusCode(202).extract().path("id");

    given().when().get(BATCHES + "/" + id).then().statusCode(200)
        .body("items[0].status", is("PENDING"));
  }

  @Test
  void cancelsTheBatchWhoseItemsHaveNotStarted() {
    String id = start("k-6", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}")
        .then().statusCode(202).extract().path("id");

    given().when().post(BATCHES + "/" + id + "/cancellations").then()
        .statusCode(200)
        .body("cancelled", is(true))
        .body("items[0].status", is("CANCELLED"));
  }

  @Test
  void refusesToStartWithoutTheMigratePermission() {
    grant(List.of("executions:read"));

    start("k-7", "{\"analysisId\":\"an-1\",\"runIds\":[\"r-1\"]}").then()
        .statusCode(403);
  }
}
