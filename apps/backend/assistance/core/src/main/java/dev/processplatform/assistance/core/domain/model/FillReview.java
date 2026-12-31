package dev.processplatform.assistance.core.domain.model;

import java.util.Optional;

/**
 * O que só o preenchimento de campo exige do valor: ser do campo pedido e,
 * quando não é vazio, apoiar-se num trecho.
 */
final class FillReview {

  private FillReview() {
  }

  static Optional<SuggestionFailure> refusalOf(Explanation explanation,
      FillTarget target, boolean quoted) {
    FieldSuggestion suggested = explanation.fieldSuggestion();
    if (suggested.isEmpty()) {
      return Optional.empty();
    }
    if (!suggested.fieldId().equals(target.fieldId())) {
      return Optional.of(SuggestionFailure.UNKNOWN_REFERENCE);
    }
    return !suggested.value().isBlank() && !quoted
        ? Optional.of(SuggestionFailure.UNKNOWN_SOURCE)
        : Optional.empty();
  }
}
