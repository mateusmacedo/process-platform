package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Comments;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Acrescenta o comentário da pessoa que faz o pedido ao cartão. */
public final class AddComment {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, CardId card, String text,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Cards cards;
  private final Comments comments;
  private final Supplier<CommentId> ids;
  private final Clock clock;

  public AddComment(Grants grants, Cards cards, Comments comments,
      Supplier<CommentId> ids, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.comments = Objects.requireNonNull(comments, "comments");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Comment> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> CardLookup
            .require(cards, command.workspace(), command.card())
            .flatMap(card -> add(command, context)));
  }

  private Uni<Comment> add(Command command, CommandContext context) {
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return comments.create(command.workspace(),
        Comment.add(ids.get(), command.card(), command.text(), by), context);
  }
}
