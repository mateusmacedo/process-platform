package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.Comment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O comentário novo do cartão. */
public record CommentRequest(
    @NotBlank @Size(max = Comment.TEXT_MAX_LENGTH) String text) {
}
