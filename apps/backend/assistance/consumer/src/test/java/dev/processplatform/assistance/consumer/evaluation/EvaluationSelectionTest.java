package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.inference.domain.model.InferenceProvider;

class EvaluationSelectionTest {

  private static final Map<InferenceProvider, String> MODELS = Map.of(
      InferenceProvider.OPENAI, "model-a", InferenceProvider.ANTHROPIC,
      "model-b");
  private static final List<EvaluationCase> CASES = EvaluationCases.all();

  @Test
  void takesEveryCaseAndModelOnceWhenNothingIsAsked() {
    EvaluationSelection selection = EvaluationSelection.of(Map.of(), CASES,
        MODELS);

    assertEquals(CASES, selection.cases());
    assertEquals(2, selection.models().size());
    assertEquals(1, selection.repetitions());
  }

  @Test
  void takesOnlyWhatIsAsked() {
    EvaluationSelection selection = EvaluationSelection.of(Map.of(
        "ASSISTANCE_EVALUATION_CASES", "B-01",
        "ASSISTANCE_EVALUATION_MODELS", "model-b",
        "ASSISTANCE_EVALUATION_REPETITIONS", "3"), CASES, MODELS);

    assertEquals(List.of("B-01"),
        selection.cases().stream().map(EvaluationCase::id).toList());
    assertEquals(List.of(new EvaluationSelection.Model(
        InferenceProvider.ANTHROPIC, "model-b")), selection.models());
    assertEquals(3, selection.repetitions());
  }

  @Test
  void takesEveryRoundOfACaseAskedByItsName() {
    EvaluationSelection selection = EvaluationSelection.of(
        Map.of("ASSISTANCE_EVALUATION_CASES", "F-01"), CASES, MODELS);

    assertEquals(3, selection.cases().size());
  }

  @ParameterizedTest
  @CsvSource(delimiter = ';', value = {
      "ASSISTANCE_EVALUATION_CASES;B-99",
      "ASSISTANCE_EVALUATION_CASES;B-01,B-99",
      "ASSISTANCE_EVALUATION_CASES;B",
      "ASSISTANCE_EVALUATION_MODELS;other",
      "ASSISTANCE_EVALUATION_REPETITIONS;0",
      "ASSISTANCE_EVALUATION_REPETITIONS;4",
      "ASSISTANCE_EVALUATION_REPETITIONS;many"})
  void refusesWhatItDoesNotKnow(String variable, String value) {
    Map<String, String> given = Map.of(variable, value);

    assertThrows(IllegalArgumentException.class,
        () -> EvaluationSelection.of(given, CASES, MODELS));
  }
}
