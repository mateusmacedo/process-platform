package dev.processplatform.board.core.domain.model;

/**
 * Fatos do comentário de um cartão (ADR 0037).
 *
 * <p>
 * NOTE: como a mudança de descrição, o fato não leva o texto, que fica no
 * comentário; e, como no painel, o comentário não entra no histórico do
 * cartão.
 */
public sealed interface CommentFact extends DomainFact {

  record CommentAdded(Occurrence occurrence, String cardId)
      implements
        CommentFact {

    @Override
    public String type() {
      return "comment.added.v1";
    }
  }

  record CommentRemoved(Occurrence occurrence, String cardId)
      implements
        CommentFact {

    @Override
    public String type() {
      return "comment.removed.v1";
    }
  }
}
