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
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class MigrationAnalysesResourceTest extends ResourceTestBase {

  private static final String PLAN_PATH = RUNS.replace("/runs",
      "/migration-plans/plan-1");
  private static final ProcessRef FROM = new ProcessRef("p-buy", 1);
  private static final ProcessRef TO = new ProcessRef("p-buy", 2);

  @Inject
  MigrationFakes.Plans plans;

  @Inject
  MigrationFakes.Analyses analyses;

  @BeforeEach
  void savedPlanAndPermission() {
    plans.clear();
    analyses.clear();
    Graph graph = Graph.of(List.of(Node.of("t1", NodeKind.TASK, "Tarefa")),
        List.of());
    plans.save(WORKSPACE, MigrationPlan.create(new MigrationPlanId("plan-1"),
        WORKSPACE, FROM, TO, graph, graph, Actor.system(), STARTED))
        .await().indefinitely();
    grant(List.of("executions:migrate"));
  }

  @Test
  void requestsTheAnalysisWithTheIdempotencyKeyAndAnswersAccepted() {
    given().header("Idempotency-Key", "k-1").when()
        .post(PLAN_PATH + "/analyses")
        .then().statusCode(202)
        .body("planId", is("plan-1"))
        .body("status", is("RUNNING"));
  }

  @Test
  void theSameKeyAnswersTheSameAnalysis() {
    String first = given().header("Idempotency-Key", "k-2").when()
        .post(PLAN_PATH + "/analyses").then().statusCode(202).extract()
        .path("id");

    given().header("Idempotency-Key", "k-2").when()
        .post(PLAN_PATH + "/analyses")
        .then().statusCode(202).body("id", is(first));
  }

  @Test
  void aMissingIdempotencyKeyIsRefused() {
    given().when().post(PLAN_PATH + "/analyses").then().statusCode(400);
  }

  @Test
  void readsTheAnalysisWithItsVerdictByRun() {
    String id = given().header("Idempotency-Key", "k-3").when()
        .post(PLAN_PATH + "/analyses").then().statusCode(202).extract()
        .path("id");
    analyses.save(WORKSPACE, finished(id)).await().indefinitely();

    given().when().get(PLAN_PATH + "/analyses/" + id)
        .then().statusCode(200)
        .body("status", is("DONE"))
        .body("entries[0].runId", is("r-1"))
        .body("entries[0].verdict", is("migratable"));
  }

  @Test
  void readsAnAnalysisWithANotMigratableRunAndItsBlocks() {
    String id = given().header("Idempotency-Key", "k-5").when()
        .post(PLAN_PATH + "/analyses").then().statusCode(202).extract()
        .path("id");
    analyses.save(WORKSPACE, refused(id)).await().indefinitely();

    given().when().get(PLAN_PATH + "/analyses/" + id)
        .then().statusCode(200)
        .body("entries[0].verdict", is("not_migratable"));
  }

  @Test
  void refusesWithoutTheMigratePermission() {
    grant(List.of("executions:read"));

    given().header("Idempotency-Key", "k-4").when()
        .post(PLAN_PATH + "/analyses").then().statusCode(403);
  }

  private static MigrationAnalysis finished(String id) {
    return new MigrationAnalysis(new MigrationAnalysisId(id),
        new MigrationPlanId("plan-1"), MigrationAnalysis.Status.DONE,
        List.of(new MigrationAnalysis.Entry(new RunId("r-1"),
            Revision.unsaved(), new RunMigrationVerdict.Migratable(
                new ResumeEntry("step-in", "act-1", 1, List.of(), Map.of(),
                    Map.of(), null, null, null),
                List.of(), List.of()))),
        Revision.unsaved(), STARTED);
  }

  private static MigrationAnalysis refused(String id) {
    return new MigrationAnalysis(new MigrationAnalysisId(id),
        new MigrationPlanId("plan-1"), MigrationAnalysis.Status.DONE,
        List.of(new MigrationAnalysis.Entry(new RunId("r-1"),
            Revision.unsaved(), new RunMigrationVerdict.NotMigratable(
                List.of()))),
        Revision.unsaved(), STARTED);
  }
}
