package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/**
 * O desfecho pedido e se esta chamada foi a que o gravou.
 *
 * @param validation
 *          a contagem da validação, ou nula quando nada foi validado
 * @param recorded
 *          {@code false} na repetição, que não gera linha nem medida nova
 */
public record ResolutionReport(SuggestionId suggestion,
    SuggestionIntent intent, SuggestionResolution resolution,
    ValidationTally validation, boolean recorded) {

  public ResolutionReport {
    Objects.requireNonNull(suggestion, "suggestion");
    Objects.requireNonNull(intent, "intent");
    Objects.requireNonNull(resolution, "resolution");
  }
}
