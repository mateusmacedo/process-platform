package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Desfaz a relação do cartão com o da outra ponta, nas duas e na mesma
 * gravação, também quando a outra ponta está arquivada. A relação que o
 * cartão não tem não muda nada, sem ler a outra ponta.
 */
public final class RemoveCardRelation {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, CardId related) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(related, "related");
    }
  }

  private final CardPolicy policy;
  private final Boards boards;
  private final Cards cards;

  public RemoveCardRelation(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    WorkspaceId workspace = command.target().workspace();
    CardId related = command.related();
    return policy.related(command.target(), (card, board, by) -> {
      if (!card.relations().contains(related)) {
        return Uni.createFrom().item(RelationChange.none(card));
      }
      return CardLookup.require(cards, workspace, related)
          .flatMap(other -> unlinked(workspace, card, board, other, by));
    });
  }

  private Uni<RelationChange> unlinked(WorkspaceId workspace, Card card,
      Board board, Card other, Authorship by) {
    return BoardLookup.require(boards, workspace, other.board())
        .map(otherBoard -> RelationChange.unlink(card, board, other,
            otherBoard, by));
  }
}
