package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CommentFact.CommentAdded;
import dev.processplatform.board.core.domain.model.CommentFact.CommentRemoved;

/**
 * Comentário de um cartão: o texto, quem o escreveu e quando.
 *
 * <p>
 * NOTE: agregado próprio, fora do cartão: comentar não muda a revisão do
 * cartão nem disputa a gravação dele. Como no painel, o comentário não se
 * edita; só quem o escreveu o remove.
 */
public record Comment(CommentId id, CardId card, PersonId author, String text,
    Instant createdAt, Revision revision) {

  public static final int TEXT_MAX_LENGTH = 2_000;

  public Comment {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(revision, "revision");
    text = Text.required(text, "O texto do comentário é obrigatório");
    if (text.length() > TEXT_MAX_LENGTH) {
      throw BoardError.invalidInput("O comentário tem no máximo "
          + TEXT_MAX_LENGTH + " caracteres");
    }
  }

  /** O comentário novo da pessoa que faz o pedido, no instante dele. */
  public static Change<Comment> add(CommentId id, CardId card, String text,
      Authorship by) {
    PersonId author = by.actor().person().orElseThrow(
        () -> new IllegalArgumentException("o comentário é de uma pessoa"));
    Comment added = new Comment(id, card, author, text, by.at(),
        Revision.unsaved());
    return Change.of(added,
        new CommentAdded(by.occurrence(id.value()), card.value()));
  }

  /** Remove o comentário; recusa com {@code forbidden} quem não o escreveu. */
  public Change<Comment> remove(Authorship by) {
    boolean byTheAuthor = by.actor().person().filter(author::equals)
        .isPresent();
    if (!byTheAuthor) {
      throw BoardError
          .forbidden("Só quem escreveu o comentário pode removê-lo.");
    }
    return Change.of(this,
        new CommentRemoved(by.occurrence(id.value()), card.value()));
  }
}
