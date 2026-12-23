package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;
import dev.processplatform.task.core.application.service.CheckTaskField;

/** O veredito; a mensagem só vem na recusa. */
public record FieldCheckResponse(
    @Schema(enumeration = {
        "accepted", "refused", "unavailable"}) String result,
    @Schema(nullable = true) String message) {

  static FieldCheckResponse of(CheckTaskField.Verdict verdict) {
    return new FieldCheckResponse(verdict.result().value(),
        verdict.message().orElse(null));
  }
}
