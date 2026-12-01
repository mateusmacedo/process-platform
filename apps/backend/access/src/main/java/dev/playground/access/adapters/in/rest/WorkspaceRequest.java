package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.domain.model.DisplayName;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WorkspaceRequest(
    @NotBlank @Size(max = DisplayName.MAX_LENGTH) String name) {
}
