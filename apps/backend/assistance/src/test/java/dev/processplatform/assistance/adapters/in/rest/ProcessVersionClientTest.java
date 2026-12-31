package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@TestProfile(ExplanationOwnersTestBase.RealOwners.class)
class ProcessVersionClientTest extends ExplanationOwnersTestBase {

  private static final String UNAVAILABLE = "definition_unavailable";

  @Test
  void asksTheVersionOfTheRun() {
    explain().then().statusCode(200).body("statements.rule.mode",
        hasItem("automatic"));

    assertEquals(1, receivedAt(VERSION_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void saysThatTheVersionWasRefused() {
    refuses(VERSION_PATH, 403);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("unreadable.source", hasItem("definition"))
        .body("limitations.code", hasItem(UNAVAILABLE));
  }

  @ParameterizedTest
  @CsvSource({"404, 1", "500, 1", "502, 2", "503, 2", "504, 2"})
  void goesOnWithoutTheVersionThatFails(int status, int calls) {
    refuses(VERSION_PATH, status);

    assertDefinitionGap();

    assertEquals(calls, receivedAt(VERSION_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void goesOnWithoutTheSlowVersion() {
    delays(VERSION_PATH, OwnerBodies.VERSION);

    assertDefinitionGap();
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"document\":{\"segredoDoDono", "{}",
      "{\"document\":null}", "{\"document\":[]}",
      "{\"document\":{\"version\":\"segredoDoDono\"}}"})
  void goesOnWithoutTheVersionThatCannotBeRead(String body) {
    answers(VERSION_PATH, body);

    assertDefinitionGap();
  }

  @Test
  void writesWhyTheVersionWasNotRead() {
    refuses(VERSION_PATH, 500);
    assertOneSourceLine("service=process reason=status_500");

    answers(VERSION_PATH,
        "{\"document\":{\"version\":\"segredoDoDono\"}}");
    assertOneSourceLine("service=process reason=");
  }

  private static void assertDefinitionGap() {
    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(200).body("runId", is("r-1")).body("limitations.code",
            hasItems(UNAVAILABLE, "source_unavailable"));
  }
}
