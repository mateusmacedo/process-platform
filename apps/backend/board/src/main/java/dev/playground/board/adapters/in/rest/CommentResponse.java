package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Comment;

/**
 * NOTE: {@code authorId} é o ID interno da pessoa que escreveu, e
 * {@code createdAt}, o instante em ISO-8601.
 */
public record CommentResponse(String id, String cardId, String authorId,
    String text, String createdAt) {

  static CommentResponse of(Comment comment) {
    return new CommentResponse(comment.id().value(), comment.card().value(),
        comment.author().value(), comment.text(),
        comment.createdAt().toString());
  }
}
