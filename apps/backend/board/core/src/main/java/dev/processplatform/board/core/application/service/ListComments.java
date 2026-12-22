package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Comments;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lista os comentários do cartão, do mais antigo ao mais recente, de
 * {@value #PAGE_SIZE} em {@value #PAGE_SIZE}.
 */
public final class ListComments {

  static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(WorkspaceId workspace, CardId card, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
    }
  }

  private final Grants grants;
  private final Cards cards;
  private final Comments comments;

  public ListComments(Grants grants, Cards cards, Comments comments) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.comments = Objects.requireNonNull(comments, "comments");
  }

  public Uni<Comments.Results> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> CardLookup.require(cards, command.workspace(),
            command.card()))
        .flatMap(card -> comments.list(command.workspace(),
            new Comments.Listing(command.card(), command.cursor(),
                PAGE_SIZE)));
  }
}
