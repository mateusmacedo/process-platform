package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.domain.model.Profile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * NOTE: o nome é opcional, porque o provedor aceita a pessoa sem ele; o
 * formato do e-mail é conferido pelo núcleo.
 */
public record InvitationRequest(
    @NotBlank @Size(max = Profile.MAX_EMAIL_LENGTH) String email,
    @Size(max = Profile.MAX_NAME_LENGTH) String name,
    @NotBlank String roleId) {
}
