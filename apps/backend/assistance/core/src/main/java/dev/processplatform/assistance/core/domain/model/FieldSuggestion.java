package dev.processplatform.assistance.core.domain.model;

/** O valor proposto para um campo de formulário; vazio quando não há. */
public record FieldSuggestion(String fieldId, String value) {

  boolean isEmpty() {
    return fieldId.isEmpty() && value.isEmpty();
  }
}
