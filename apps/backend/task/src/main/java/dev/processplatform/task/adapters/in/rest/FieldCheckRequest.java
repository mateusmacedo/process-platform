package dev.processplatform.task.adapters.in.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** O valor que a pessoa acabou de digitar num campo conferido numa API. */
public record FieldCheckRequest(@NotBlank String fieldId,
    @NotNull String value) {
}
