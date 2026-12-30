package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.idempotency.IdempotencyKey;

/** Os valores que chegam no pedido, e o que cada um recusa. */
class RequestValuesTest {

  private static final SuggestionBase BASE = new SuggestionBase("p-1", 1, 0,
      List.of());
  private static final SuggestionBase NO_PROCESS = new SuggestionBase(null, 0,
      0, List.of());
  private static final SuggestionSelection BRANCH = new SuggestionSelection(
      "n1", "b1", "");
  private static final SuggestionSelection FIELD = new SuggestionSelection(
      "n1", "", "f1");

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "com espaço", "com#separador", "com\u0007sino"})
  void refusesAnIdentifierThatWouldBreakTheKeys(String value) {
    assertInvalid(() -> new WorkspaceId(value));
  }

  @Test
  void refusesAnIdentifierThatIsTooLong() {
    String longest = "x".repeat(128);

    assertEquals(longest, new WorkspaceId(longest).value());
    assertInvalid(() -> new WorkspaceId(longest + "x"));
  }

  @Test
  void givesTheSameIdOnlyToTheSameRequest() {
    WorkspaceId workspace = new WorkspaceId("w-1");
    SuggestionId id = SuggestionId.of(workspace, new PersonId("p-1"),
        new IdempotencyKey("2"));

    assertEquals(32, id.value().length());
    assertEquals(id, SuggestionId.of(workspace, new PersonId("p-1"),
        new IdempotencyKey("2")));
    assertNotEquals(id, SuggestionId.of(workspace, new PersonId("p-"),
        new IdempotencyKey("12")));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = " ")
  void refusesARequestWithoutText(String text) {
    assertInvalid(() -> new SuggestionRequest(
        SuggestionIntent.DESCRIBE_PROCESS, text, List.of(), BASE,
        SuggestionSelection.nothing()));
  }

  @Test
  void describesAProcessThatDoesNotExistYet() {
    assertDoesNotThrow(() -> request(SuggestionIntent.DESCRIBE_PROCESS,
        NO_PROCESS, SuggestionSelection.nothing()));
  }

  @Test
  void refusesToEditWithoutTheProcess() {
    assertInvalid(
        () -> request(SuggestionIntent.EDIT_BRANCH, NO_PROCESS, BRANCH));
    assertInvalid(
        () -> request(SuggestionIntent.EDIT_FIELD, NO_PROCESS, FIELD));
  }

  @Test
  void refusesToEditWithoutTheSelectedItem() {
    assertDoesNotThrow(
        () -> request(SuggestionIntent.EDIT_BRANCH, BASE, BRANCH));
    assertDoesNotThrow(
        () -> request(SuggestionIntent.EDIT_FIELD, BASE, FIELD));
    assertInvalid(() -> request(SuggestionIntent.EDIT_BRANCH, BASE, FIELD));
    assertInvalid(() -> request(SuggestionIntent.EDIT_FIELD, BASE, BRANCH));
  }

  @Test
  void refusesABranchOrAFieldWithoutItsStep() {
    assertInvalid(() -> new SuggestionSelection("", "b1", ""));
    assertInvalid(() -> new SuggestionSelection(null, null, "f1"));
  }

  @Test
  void countsTheAnswersInTheLengthOfTheText() {
    SuggestionRequest request = new SuggestionRequest(
        SuggestionIntent.DESCRIBE_PROCESS, "12345",
        List.of(new GivenAnswer("12", "345")), BASE,
        SuggestionSelection.nothing());

    assertDoesNotThrow(() -> request.requireTextUpTo(10));
    assertInvalid(() -> request.requireTextUpTo(9));
  }

  @Test
  void refusesAnAnswerWithoutQuestionOrText() {
    assertInvalid(() -> new GivenAnswer(null, "Sim"));
    assertInvalid(() -> new GivenAnswer(" ", "Sim"));
    assertInvalid(() -> new GivenAnswer("Quem?", null));
    assertInvalid(() -> new GivenAnswer("Quem?", " "));
  }

  @Test
  void refusesABaseThatCannotExist() {
    List<String> deep = Collections.nCopies(21, "n1");

    assertInvalid(() -> new SuggestionBase("p-1", -1, 0, List.of()));
    assertInvalid(() -> new SuggestionBase("p-1", 0, -1, List.of()));
    assertInvalid(() -> new SuggestionBase("p 1", 0, 0, List.of()));
    assertInvalid(() -> new SuggestionBase("p-1", 0, 0, List.of("n 1")));
    assertInvalid(() -> new SuggestionBase("p-1", 0, 0, deep));
  }

  @ParameterizedTest
  @EnumSource(SuggestionIntent.class)
  void readsBackTheCodeOfEveryIntent(SuggestionIntent intent) {
    assertEquals(Optional.of(intent), SuggestionIntent.of(intent.value()));
  }

  @Test
  void doesNotKnowAnotherIntent() {
    assertEquals(Optional.empty(), SuggestionIntent.of("explainCase"));
  }

  private static SuggestionRequest request(SuggestionIntent intent,
      SuggestionBase base, SuggestionSelection selection) {
    return new SuggestionRequest(intent, "Texto", List.of(), base, selection);
  }

  private static void assertInvalid(Executable creation) {
    AssistanceError error = assertThrows(AssistanceError.class, creation);
    assertEquals(AssistanceError.Code.INVALID_INPUT, error.code());
  }
}
