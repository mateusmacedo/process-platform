package dev.processplatform.assistance.consumer.evaluation;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.OpenQuestion;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;

/**
 * O que a resposta de um caso entregou. Leva o texto gerado: vai só para o
 * diretório ignorado pelo git, nunca para o log nem para o relatório.
 */
record EvaluationOutcome(String status, List<Map<String, Object>> operations,
    List<String> questions, List<String> understandings, String explanation,
    List<String> limitations, String fieldId, String value) {

  private static final String ACCEPTED = "accepted";

  static EvaluationOutcome without(String status) {
    return new EvaluationOutcome(status, List.of(), List.of(), List.of(), "",
        List.of(), "", "");
  }

  static EvaluationOutcome of(Suggestion answered,
      List<SuggestionPart> parts) {
    if (answered.status() != SuggestionStatus.READY) {
      return without(answered.failure() == null
          ? answered.status().value()
          : answered.failure().value());
    }
    Proposal proposal = answered.proposal();
    return new EvaluationOutcome(ACCEPTED, operationsOf(proposal),
        proposal.openQuestions().stream()
            .map(OpenQuestion::question).toList(),
        parts.stream().map(SuggestionPart::understanding)
            .filter(Objects::nonNull).filter(text -> !text.isBlank()).toList(),
        proposal.explanation().text(), proposal.explanation().limitations(),
        proposal.explanation().fieldSuggestion().fieldId(),
        proposal.explanation().fieldSuggestion().value());
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> operationsOf(Proposal proposal) {
    return (List<Map<String, Object>>) proposal.toValues().get("operations");
  }
}
