package dev.processplatform.assistance.core.domain.model;

/**
 * A parte aceita, com os valores já lidos na forma canônica, ou o motivo da
 * recusa dela; nunca os dois.
 */
public record PartVerdict(SuggestionPart part, SuggestionFailure refusal) {

  static PartVerdict accepted(SuggestionPart part) {
    return new PartVerdict(part, null);
  }

  static PartVerdict refused(SuggestionFailure reason) {
    return new PartVerdict(null, reason);
  }

  public boolean isAccepted() {
    return refusal == null;
  }
}
