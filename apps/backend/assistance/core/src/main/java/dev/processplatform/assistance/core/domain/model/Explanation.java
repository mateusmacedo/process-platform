package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Por que a proposta é assim: o texto, os itens do desenho em que ele se
 * apoia, o que não deu para afirmar e, quando couber, o valor para um campo.
 */
public record Explanation(String text, List<DesignReference> references,
    List<String> limitations, FieldSuggestion fieldSuggestion) {

  public Explanation {
    Objects.requireNonNull(fieldSuggestion, "fieldSuggestion");
    references = List.copyOf(references);
    limitations = List.copyOf(limitations);
  }
}
