package dev.processplatform.process.adapters.in.rest;

import jakarta.validation.constraints.NotBlank;

/** O texto inteiro do arquivo de JSON Schema que a pessoa trouxe. */
public record SchemaConversionRequest(@NotBlank String schema) {
}
