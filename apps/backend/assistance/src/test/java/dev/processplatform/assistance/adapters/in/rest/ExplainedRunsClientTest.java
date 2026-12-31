package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@TestProfile(ExplanationOwnersTestBase.RealOwners.class)
class ExplainedRunsClientTest extends ExplanationOwnersTestBase {

  private static final String DECISION = "statements.find { it.kind == 'decision' }";
  private static final String GAP = "source_unavailable";

  @Test
  void convertsTheRunTheTimelineAndTheVersionOfTheOwners() {
    explain().then().statusCode(200).body("runId", is("r-1"))
        .body("processId", is("p-1")).body("processVersion", is(3))
        .body(DECISION + ".rule.mode", is("automatic"))
        .body(DECISION + ".rule.exits[0].condition",
            is("etapas.pedido.valor > 1000"))
        .body(DECISION + ".rule.exits[1].isDefault", is(true))
        .body(DECISION + ".data[0].value", is(1000.0f))
        .body(DECISION + ".takenExits", is(List.of("demais")))
        .body(DECISION + ".references.kind",
            hasItems("run", "version", "event"))
        .body("linkedRuns.runId", hasItem("r-parent"))
        .body("limitations.code", not(hasItem(GAP)));

    assertEveryCallCarriesTheCaller();
  }

  @Test
  void convertsTheClosingOfTheRun() {
    answers(RUN_PATH,
        OwnerBodies.run(OwnerBodies.closing("2026-12-29T12:00:00Z")));

    explain().then().statusCode(200)
        .body("statements.closingCause", hasItem("completed"));
  }

  @Test
  void acceptsTheRunWithoutTheOptionalParts() {
    answers(RUN_PATH, OwnerBodies.sparseRun());

    explain().then().statusCode(200).body("runId", is("r-1"))
        .body("limitations.code", not(hasItem(GAP)));
  }

  @Test
  void asksTheNextPageOfTheTimelineWithTheCursorOfTheRun() {
    answers(TIMELINE_PATH,
        OwnerBodies.page(OwnerBodies.childEntry(), "t2"));
    answersPage(TIMELINE_PATH, "t2",
        OwnerBodies.page(OwnerBodies.decidedEntry(), null));

    explain().then().statusCode(200)
        .body("linkedRuns.runId", hasItem("r-child"))
        .body(DECISION + ".references.id", hasItem("e-1"));

    assertEquals(List.of("", "cursor=t2"), receivedAt(TIMELINE_PATH).stream()
        .map(call -> call.get("query")).toList());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void takesTheLastRunOfTheLastPage() {
    answers(RUNS_PATH, OwnerBodies.runList("p2", "r-older"));
    answersPage(RUNS_PATH, "p2",
        OwnerBodies.runList(null, "r-old", "r-1"));

    explain().then().statusCode(200).body("runId", is("r-1"));

    assertEquals(List.of("", "cursor=p2"), receivedAt(RUNS_PATH).stream()
        .map(call -> call.get("query")).toList());
    assertEveryCallCarriesTheCaller();
  }

  // WHY: o DynamoDB devolve a chave de continuação quando a página enche,
  // mesmo sem mais itens, e a página seguinte vem vazia.
  @Test
  void keepsTheLastRunWhenTheLastPageIsEmpty() {
    answers(RUNS_PATH, OwnerBodies.runList("p2", "r-1"));
    answersPage(RUNS_PATH, "p2", OwnerBodies.runList(null));

    explain().then().statusCode(200).body("runId", is("r-1"));
  }

  @Test
  void readsUpToTenPagesOfRuns() {
    pagesOfRuns(null);

    explain().then().statusCode(200).body("runId", is("r-1"));

    assertEquals(10, receivedAt(RUNS_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void treatsAnEleventhPageAsNoAnswer() {
    pagesOfRuns("p11");

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(200).body("runId", nullValue())
          .body("limitations.code", hasItem(GAP));

      assertEquals(1, lines.containing("reason=too_many_runs").size(),
          () -> lines.all().toString());
    }
    assertEquals(10, receivedAt(RUNS_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  private static void pagesOfRuns(String cursorOfTheTenth) {
    answers(RUNS_PATH, OwnerBodies.runList("p2", "r-0"));
    for (int page = 2; page < 10; page++) {
      answersPage(RUNS_PATH, "p" + page,
          OwnerBodies.runList("p" + (page + 1), "r-0"));
    }
    answersPage(RUNS_PATH, "p10",
        OwnerBodies.runList(cursorOfTheTenth, "r-1"));
  }

  @Test
  void showsNoRunForACardWithoutRuns() {
    answers(RUNS_PATH, OwnerBodies.runList(null));

    explain().then().statusCode(200).body("runId", nullValue())
        .body("limitations.code", not(hasItem(GAP)));

    assertEquals(List.of(), receivedAt(RUN_PATH));
  }

  @ParameterizedTest
  @ValueSource(strings = {"list", "view"})
  void saysWhichSourceTheRunRefused(String call) {
    refuses(call.equals("list") ? RUNS_PATH : RUN_PATH, 403);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", nullValue())
        .body("unreadable.source", hasItem("execution"));

    assertEveryCallCarriesTheCaller();
  }

  @Test
  void answersNotFoundForTheAskedRunThatDoesNotExist() {
    refuses(RUN_PATH, 404);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explainTheRun).then()
        .statusCode(404).body("error.code", is("not_found"));

    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @CsvSource({"list, 404, 1", "list, 500, 1", "list, 502, 2", "list, 503, 2",
      "list, 504, 2", "view, 404, 1", "view, 500, 1", "view, 502, 2",
      "view, 503, 2", "view, 504, 2"})
  void goesOnWithoutTheRunThatFails(String call, int status, int calls) {
    String path = call.equals("list") ? RUNS_PATH : RUN_PATH;
    refuses(path, status);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", nullValue())
        .body("limitations.code", hasItem(GAP))
        .body("statements.kind", hasItems("card", "waiting"));

    assertEquals(calls, receivedAt(path).size());
    assertEquals(1, receivedAt(TASKS_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @ValueSource(ints = {403, 404, 500})
  void writesWhyTheRunWasNotRead(int status) {
    refuses(RUNS_PATH, status);

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(200);

      assertEquals(1,
          lines.containing(
              "Source query failed service=run reason=status_" + status).size(),
          () -> lines.all().toString());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"list", "view"})
  void keepsTheCallerAfterTheRunTimesOut(String call) {
    boolean list = call.equals("list");
    delays(list ? RUNS_PATH : RUN_PATH, list
        ? OwnerBodies.runList(null, "r-1")
        : OwnerBodies.run("null"));

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", nullValue())
        .body("limitations.code", hasItem(GAP));

    assertEquals(1, receivedAt(TASKS_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"items\":[segredoDoDono", "{}"})
  void goesOnWithoutTheListThatCannotBeRead(String body) {
    answers(RUNS_PATH, body);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", nullValue())
        .body("limitations.code", hasItem(GAP));
  }

  @Test
  void writesThatTheAnswerOfTheRunCouldNotBeRead() {
    answers(RUNS_PATH, "{\"items\":[segredoDoDono");

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(200);

      assertEquals(1,
          lines.containing(
              "Source query failed service=run reason=unreadable_body").size(),
          () -> lines.all().toString());
    }
  }

  // WHY: a primeira página chega antes do prazo por chamada e a segunda ainda
  // está no ar quando o prazo da linha do tempo vence, o que cancela a consulta.
  @Test
  void writesNoFailureForTheTimelineCutAfterItsFirstPage() {
    delaysPage(TIMELINE_PATH, "",
        OwnerBodies.page(OwnerBodies.decidedEntry(), "t2"), SLOW_MILLIS / 2);
    delaysPage(TIMELINE_PATH, "t2",
        OwnerBodies.page(OwnerBodies.childEntry(), null), SLOW_MILLIS);

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(200)
          .body("limitations.code", hasItem("timeline_truncated"))
          .body("limitations.code", not(hasItem(GAP)));

      assertEquals(List.of(), lines.containing("Source query failed"));
      assertEquals(1,
          lines.containing("Source query cut service=run reason=cancelled")
              .size(),
          () -> lines.all().toString());
    }
  }

  @Test
  void writesWhyTheViewOfTheRunCouldNotBeUnderstood() {
    answers(RUN_PATH, OwnerBodies.run(OwnerBodies.closing("ontem")));

    assertOneSourceLine("service=run reason=DateTimeParseException");
  }

  @Test
  void writesWhyTheTimelineCouldNotBeUnderstood() {
    answers(TIMELINE_PATH, OwnerBodies.page(OwnerBodies.decidedEntry()
        .replace("2026-12-29T11:00:00Z", "ontem"), null));

    assertOneSourceLine("service=run reason=DateTimeParseException");
  }

  @Test
  void writesWhyTheRunsOfTheCardCouldNotBeUnderstood() {
    answers(RUNS_PATH, "{}");

    assertOneSourceLine("service=run reason=");
  }

  @Test
  void goesOnWithoutTheRunThatCannotBeRead() {
    for (String body : List.of("{\"runId\":\"segredoDoDono", "{}",
        OwnerBodies.run(OwnerBodies.closing("ontem")))) {
      answers(RUN_PATH, body);

      explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
          .statusCode(200).body("runId", nullValue())
          .body("limitations.code", hasItem(GAP));
    }
  }

  @ParameterizedTest
  @CsvSource({"500, 1", "502, 2", "503, 2", "504, 2", "404, 1"})
  void keepsTheRunWhenTheTimelineFails(int status, int calls) {
    refuses(TIMELINE_PATH, status);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", is("r-1"))
        .body("limitations.code", hasItems(GAP, "timeline_truncated"));

    assertEquals(calls, receivedAt(TIMELINE_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void saysThatTheTimelineWasRefused() {
    refuses(TIMELINE_PATH, 403);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", is("r-1"))
        .body("unreadable.source", hasItem("execution"));
  }

  @Test
  void keepsTheRunWhenTheTimelineTimesOutOrCannotBeRead() {
    delays(TIMELINE_PATH,
        OwnerBodies.page(OwnerBodies.decidedEntry(), null));
    assertTimelineGap();

    for (Map.Entry<String, String> body : Map.of("broken",
        "{\"items\":[segredoDoDono", "noItems", "{}", "noBody",
        OwnerBodies.page("{\"eventId\":\"e-1\",\"type\":\"x\","
            + "\"occurredAt\":\"2026-12-29T11:00:00Z\",\"actor\":\"a\"}",
            null))
        .entrySet()) {
      answers(TIMELINE_PATH, body.getValue());
      assertTimelineGap();
    }
  }

  private static void assertTimelineGap() {
    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", is("r-1"))
        .body("limitations.code", hasItem(GAP));
  }
}
