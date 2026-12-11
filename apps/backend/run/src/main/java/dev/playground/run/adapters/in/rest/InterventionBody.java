package dev.playground.run.adapters.in.rest;

import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** O motivo que a pessoa dá ao cancelar, pausar ou retomar, quando dá. */
public record InterventionBody(
    @Schema(nullable = true) @Size(max = 500) String reason) {

  Optional<String> reasonGiven() {
    return Optional.ofNullable(reason);
  }
}
