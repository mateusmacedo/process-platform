package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.port.out.Comments;

/**
 * Uma página dos comentários do cartão, do mais antigo ao mais recente; o
 * {@code nextCursor} pede a seguinte e é {@code null} na última.
 */
public record CommentsResponse(List<CommentResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static CommentsResponse of(Comments.Results results) {
    return new CommentsResponse(
        results.comments().stream().map(CommentResponse::of).toList(),
        results.nextCursor());
  }
}
