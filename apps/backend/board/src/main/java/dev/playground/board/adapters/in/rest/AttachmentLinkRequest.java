package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Attachment;
import dev.playground.board.core.domain.model.Attachment.WebLink;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * O link anexado ao cartão: o nome e o endereço {@code http} ou {@code https}.
 */
public record AttachmentLinkRequest(
    @NotBlank @Size(max = Attachment.NAME_MAX_LENGTH) String name,
    @NotBlank @Size(max = WebLink.URL_MAX_LENGTH) String url) {
}
