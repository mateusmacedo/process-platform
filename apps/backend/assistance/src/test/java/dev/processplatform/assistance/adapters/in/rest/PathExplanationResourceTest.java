package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.PathSamples;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class PathExplanationResourceTest extends ApiTestBase {

  private static final String EXPLANATIONS = BASE + "/explanations";
  private static final String CARD_TEXT = "texto-do-cartao-que-nao-vai-para-o-log";
  private static final String DECISION = "statements.find { it.kind == 'decision' }";
  private static final String SILENT = "limitations.find { it.code == 'source_unavailable' }";

  @Inject
  StubExplainedCards cards;

  @Inject
  StubExplainedRuns runs;

  @Inject
  StubExplainedVersions versions;

  @Inject
  StubExplainedTasks tasks;

  @BeforeEach
  void startWithTheOrderOfOneThousand() {
    cards.clear();
    runs.clear();
    versions.clear();
    tasks.clear();
  }

  private static Response explain() {
    return given().queryParam("cardId", PathSamples.CARD).get(EXPLANATIONS);
  }

  @Test
  void explainsWhyTheOrderOfOneThousandDidNotGoToTheBoardOfDirectors() {
    explain().then().statusCode(200)
        .body("cardId", is("c-1"))
        .body("runId", is("r-1"))
        .body("processId", is("p-1"))
        .body("processVersion", is(3))
        .body("generatedAt", notNullValue())
        .body(DECISION + ".rule.mode", is("automatic"))
        .body(DECISION + ".rule.exits[0].condition",
            is(PathSamples.CONDITION))
        .body(DECISION + ".rule.exits[1].isDefault", is(true))
        .body(DECISION + ".data[0].step", is("pedido"))
        .body(DECISION + ".data[0].value", is(1000.0f))
        .body(DECISION + ".takenExits", is(List.of("demais")))
        .body(DECISION + ".references.kind",
            hasItems("run", "version", "event"))
        .body("limitations.code", hasItem("condition_not_recorded"))
        .body("limitations[0].text", notNullValue());
  }

  @Test
  void refusesWhoCannotReadTheBoards() {
    grants.allow(Scenario.WORKSPACE, AssistancePermission.READ_PROCESSES);

    explain().then().statusCode(403).body("error.code", is("forbidden"));
  }

  @Test
  void refusesWithTheAssistanceTurnedOff() {
    store.clear();

    explain().then().statusCode(409)
        .body("error.code", is("assistance_disabled"));
  }

  @Test
  void doesNotShowTheCardOfAnotherWorkspace() {
    explain().then().statusCode(200);

    given().queryParam("cardId", PathSamples.CARD)
        .get("/v1/workspaces/w-2/assistance/explanations").then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"cardId", "runId"})
  void refusesAnIdentifierThatIsNotOne(String parameter) {
    for (String malformed : List.of("a b", "a#b", "x".repeat(129))) {
      Map<String, String> query = new HashMap<>(
          Map.of("cardId", PathSamples.CARD, "runId", PathSamples.RUN));
      query.put(parameter, malformed);
      given().queryParams(query).get(EXPLANATIONS).then()
          .statusCode(400).body("error.code", is("invalid_input"));
    }
  }

  @Test
  void doesNotShowTheRunOfAnotherCard() {
    given().queryParam("cardId", PathSamples.CARD)
        .queryParam("runId", PathSamples.RUN).get(EXPLANATIONS).then()
        .statusCode(200);
    runs.fake().holds(PathSamples.run("", "c-9", List.of()));

    given().queryParam("cardId", PathSamples.CARD)
        .queryParam("runId", PathSamples.RUN).get(EXPLANATIONS).then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void answersUnavailableWhenTheBoardDoesNotAnswer() {
    cards.fake().failWith(new IllegalStateException("fora do ar"));

    explain().then().statusCode(503);
  }

  @Test
  void answersWithoutTheRunWhenItDoesNotAnswer() {
    runs.fake().failWith(new IllegalStateException("fora do ar"));

    explain().then().statusCode(200)
        .body(SILENT + ".source", is("execution"))
        .body(SILENT + ".text",
            is("A leitura da execução não se completou."))
        .body("statements.kind", hasItem("card"));
  }

  @Test
  void namesTheSilentSourceInTheLine() {
    runs.fake().failWith(new IllegalStateException("fora do ar"));

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(200);

      List<String> written = lines.containing("path_explained");
      assertEquals(1, written.size(), () -> lines.all().toString());
      assertTrue(written.get(0).contains("unavailable=[execution]"),
          written.toString());
    }
  }

  @Test
  void writesOneLineAndOneMeasureWithoutTheContentOfTheCard() {
    grants.allow(Scenario.WORKSPACE, AssistancePermission.READ_BOARDS,
        AssistancePermission.READ_EXECUTIONS,
        AssistancePermission.READ_PROCESSES);
    runs.fake().holds(waitingRunWithTheValue(CARD_TEXT));

    try (CapturedLines lines = CapturedLines.of("dev.processplatform");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      explain().then().statusCode(200)
          .body(DECISION + ".data[0].value", is(CARD_TEXT));

      List<String> written = lines.containing("path_explained");
      assertEquals(1, written.size(), () -> lines.all().toString());
      for (String field : List.of("explainPath", "partial", "statements",
          "unsupported", "condition_not_recorded", "unreadable", "tasks",
          "duration_ms")) {
        assertTrue(written.get(0).contains(field), field + " " + written);
      }
      assertFalse(measures.containing("partial").isEmpty(),
          () -> measures.all().toString());
      assertFalse(measures.containing("condition_not_recorded").isEmpty(),
          () -> measures.all().toString());
      assertEquals(List.of(), lines.containing(CARD_TEXT));
      assertEquals(List.of(), lines.containing(PathSamples.CONDITION));
      assertEquals(List.of(), measures.containing(CARD_TEXT));
    }
  }

  @Test
  void writesTheRefusalOfTheAssistanceTurnedOff() {
    store.clear();

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(409);

      assertOutcome(lines, "refused");
    }
  }

  @Test
  void writesThatTheExplanationWasUnavailable() {
    cards.fake().failWith(new IllegalStateException("fora do ar"));

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(503);

      assertOutcome(lines, "unavailable");
    }
  }

  @Test
  void doesNotShowACardThatTheBoardDoesNotHave() {
    explain().then().statusCode(200);
    cards.fake().failWith(AssistanceError.notFound());

    explain().then().statusCode(404).body("error.code", is("not_found"));
  }

  private static PathExplanationRun waitingRunWithTheValue(String value) {
    Map<String, PathExplanationRun.StepData> data = new HashMap<>(
        PathSamples.data(""));
    data.put(PathSamples.REQUEST,
        new PathExplanationRun.StepData(Map.of("valor", value),
            Optional.empty(), Optional.empty(), Map.of(), List.of()));
    PathExplanationRun run = PathSamples.run("", PathSamples.CARD, List.of(
        PathSamples.waitingForPerson("a-1", PathSamples.TASK)));
    return new PathExplanationRun(run.runId(), run.cardId(), run.processId(),
        run.processVersion(), data, run.takenExits(), run.activations(),
        run.start(), run.closing(), run.parentRunId(), run.migratedFrom());
  }

  private static void assertOutcome(CapturedLines lines, String outcome) {
    List<String> written = lines.containing("path_explained");
    assertEquals(1, written.size(), () -> lines.all().toString());
    assertTrue(written.get(0).contains("outcome=" + outcome),
        written.toString());
  }
}
