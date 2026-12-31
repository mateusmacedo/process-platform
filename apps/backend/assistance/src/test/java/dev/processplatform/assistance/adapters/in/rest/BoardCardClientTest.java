package dev.processplatform.assistance.adapters.in.rest;

import static org.hamcrest.Matchers.hasItem;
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
class BoardCardClientTest extends ExplanationOwnersTestBase {

  private static final String CARD_STATEMENT = "statements.find { it.kind == 'card' }";

  @Test
  void readsTheCardOfTheBoard() {
    explain().then().statusCode(200).body("cardId", is("c-1"))
        .body(CARD_STATEMENT + ".card.columnId", is("col-1"));

    assertEquals(1, receivedAt(CARD_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @CsvSource({"403, forbidden", "404, not_found"})
  void answersWhatTheBoardRefused(int status, String code) {
    refuses(CARD_PATH, status);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(status).body("error.code", is(code));

    assertEquals(1, received().size());
    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @CsvSource({"500, 1", "502, 2", "503, 2", "504, 2"})
  void answersUnavailableWhenTheBoardFails(int status, int calls) {
    refuses(CARD_PATH, status);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(503).body("error.code", is("board_unavailable"));

    assertEquals(calls, receivedAt(CARD_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @Test
  void givesUpOnASlowBoard() {
    delays(CARD_PATH, OwnerBodies.CARD);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(503).body("error.code", is("board_unavailable"));

    assertEquals(1, receivedAt(CARD_PATH).size());
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"id\":\"segredoDoDono", "[]", "{}"})
  void answersUnavailableWhenTheCardCannotBeRead(String body) {
    answers(CARD_PATH, body);

    explainedWithoutLeaking(ExplanationOwnersTestBase::explain).then()
        .statusCode(503).body("error.code", is("board_unavailable"));
  }

  @Test
  void keepsTheTypeOfTheCard() {
    answers(CARD_PATH,
        OwnerBodies.CARD.replace("\"typeId\":null", "\"typeId\":\"k-1\""));

    explain().then().statusCode(200)
        .body("statements.card.typeId", hasItem("k-1"));
  }
}
