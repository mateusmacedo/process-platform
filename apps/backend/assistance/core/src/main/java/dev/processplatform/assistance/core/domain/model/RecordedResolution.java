package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O desfecho como fica guardado.
 *
 * @param validation
 *          a contagem da validação, ou nula quando nada foi validado
 */
public record RecordedResolution(SuggestionResolution resolution,
    ValidationTally validation, Instant resolvedAt) {

  public RecordedResolution {
    Objects.requireNonNull(resolution, "resolution");
    Objects.requireNonNull(resolvedAt, "resolvedAt");
  }
}
