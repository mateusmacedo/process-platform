package dev.processplatform.run.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import jakarta.validation.constraints.Size;

/** O motivo que a pessoa dá ao cancelar, pausar ou retomar, quando dá. */
public record InterventionBody(
    @Schema(nullable = true) @Size(max = 500) String reason) {

  Optional<String> reasonGiven() {
    return Optional.ofNullable(reason);
  }
}
