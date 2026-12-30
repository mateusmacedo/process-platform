package dev.processplatform.task.adapters.in.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** O valor que a pessoa acabou de digitar num campo conferido numa API. */
public record FieldCheckRequest(@NotBlank String fieldId,
    @NotNull String value,
    @Schema(nullable = true,
        description = "O grupo do subcampo conferido") String groupId) {
}
