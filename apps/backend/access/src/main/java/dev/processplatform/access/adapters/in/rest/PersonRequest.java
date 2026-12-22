package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.domain.model.Profile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PersonRequest(
    @NotBlank @Size(max = Profile.MAX_EMAIL_LENGTH) String email,
    @NotBlank @Size(max = Profile.MAX_NAME_LENGTH) String name) {
}
