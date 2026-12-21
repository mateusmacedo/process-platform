package dev.playground.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.Comment;
import dev.playground.board.core.domain.model.CommentId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Comments;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Remove o comentário do cartão; só quem o escreveu o remove. */
public final class RemoveComment {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, CardId card, CommentId comment,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(comment, "comment");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Cards cards;
  private final Comments comments;
  private final Clock clock;

  public RemoveComment(Grants grants, Cards cards, Comments comments,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.comments = Objects.requireNonNull(comments, "comments");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> CardLookup
            .require(cards, command.workspace(), command.card())
            .flatMap(card -> comments.find(command.workspace(),
                command.card(), command.comment()))
            .onItem().ifNull()
            .failWith(() -> BoardError.notFound("Comentário não encontrado"))
            .flatMap(comment -> remove(comment, command, context)));
  }

  private Uni<Void> remove(Comment comment, Command command,
      CommandContext context) {
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return comments.delete(command.workspace(), comment.remove(by), context);
  }
}
