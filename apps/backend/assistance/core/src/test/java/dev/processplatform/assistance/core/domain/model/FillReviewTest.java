package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.FillSamples.FIELD;
import static dev.processplatform.assistance.core.domain.model.FillSamples.MOTIVE;
import static dev.processplatform.assistance.core.domain.model.FillSamples.VALUE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A conferência do que o modelo entrega para preencher um campo. */
class FillReviewTest {

  private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

  private final Suggestion suggestion = FillSamples.pending(
      new WorkspaceId("w-1"), new PersonId("p-ana"), "Cite a troca do disco",
      NOW);

  @ParameterizedTest
  @ValueSource(strings = {MOTIVE, "notebook atual", "Cite a troca do disco",
      "Justifique a compra", "1000"})
  void acceptsAnExcerptOfASourceOrOfThePersonsText(String excerpt) {
    assertEquals(Optional.empty(),
        suggestion.refusalOf(FillSamples.understood(excerpt), List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"O orcamento ja foi aprovado",
      "O notebook atual queimou", "Compra de notebook urgente"})
  void refusesAnInventedExcerpt(String excerpt) {
    assertEquals(Optional.of(SuggestionFailure.UNKNOWN_SOURCE),
        suggestion.refusalOf(FillSamples.understood(excerpt), List.of()));
  }

  @Test
  void acceptsTheValueOfTheAskedFieldBackedByAnExcerpt() {
    ProposalVerdict verdict = review(FillSamples.understood(MOTIVE),
        FillSamples.valued(FIELD, VALUE));

    assertNull(verdict.refusal());
    assertNotNull(verdict.proposal());
    assertEquals(new FieldSuggestion(FIELD, VALUE),
        verdict.proposal().explanation().fieldSuggestion());
    assertEquals(List.of(), verdict.proposal().operations());
  }

  @Test
  void acceptsTheEmptyValueWithTheLimitationWhenThereIsNoBasis() {
    ProposalVerdict verdict = review(
        FillSamples.valued(FIELD, "", "As fontes nao dizem o motivo"));

    assertNull(verdict.refusal());
    assertEquals("", verdict.proposal().explanation().fieldSuggestion()
        .value());
    assertEquals(List.of("As fontes nao dizem o motivo"),
        verdict.proposal().explanation().limitations());
  }

  @Test
  void refusesAValueForAFieldThatWasNotAsked() {
    ProposalVerdict verdict = review(FillSamples.understood(MOTIVE),
        FillSamples.valued(FillSamples.SHORT_FIELD, VALUE));

    assertNotNull(verdict.refusal());
  }

  @Test
  void refusesAValueWithoutAnyExcerpt() {
    ProposalVerdict verdict = review(FillSamples.understood(""),
        FillSamples.valued(FIELD, VALUE));

    assertNotNull(verdict.refusal());
  }

  @Test
  void refusesAnyOperationOnTheDesign() {
    ProposalVerdict verdict = review(FillSamples.understood(MOTIVE),
        Parts.comparison("valor", "5000"));

    assertEquals(SuggestionFailure.OUT_OF_CONTRACT, verdict.refusal());
  }

  @Test
  void offersOnlyTheDeliveryOfPartsAndNoneThatActs() {
    List<String> names = PartTool.offeredTo(SuggestionIntent.FILL_FIELD)
        .stream().map(tool -> tool.definition().name()).toList();

    assertEquals(List.of("declare_understanding", "ask_question", "explain",
        "revise_understanding", "revise_question", "revise_explanation"),
        names);
  }

  @ParameterizedTest
  @ValueSource(strings = {"EDIT_BRANCH", "EDIT_FIELD", "DESCRIBE_PROCESS"})
  void keepsRefusingAFieldValueInTheOtherIntentions(String intent) {
    ProposalVerdict verdict = new ProposalReview(
        SuggestionIntent.valueOf(intent), new SuggestionSelection(
            Purchase.DECISION, Purchase.HIGH, ""),
        Purchase.graph())
        .of(new SuggestedParts(List.of(
            FillSamples.valued(FIELD, VALUE).numbered(1))).assembled());

    assertEquals(SuggestionFailure.OUT_OF_CONTRACT, verdict.refusal());
  }

  private ProposalVerdict review(SuggestionPart... parts) {
    for (int index = 0; index < parts.length; index++) {
      parts[index] = parts[index].numbered(index + 1);
    }
    return suggestion.reviewParts(List.of(parts));
  }
}
