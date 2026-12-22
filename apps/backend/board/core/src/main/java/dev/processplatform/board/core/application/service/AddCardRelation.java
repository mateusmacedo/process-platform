package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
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
 * Relaciona o cartão com um cartão de outro quadro do mesmo workspace, nas
 * duas pontas e na mesma gravação. O cartão de outro workspace é lido como
 * inexistente (ADR 0033) e recusado como o que não existe.
 */
public final class AddCardRelation {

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

  public AddCardRelation(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    WorkspaceId workspace = command.target().workspace();
    return policy.related(command.target(),
        (card, board, by) -> cards.find(workspace, command.related())
            .flatMap(other -> linked(workspace, card, board, other, by)));
  }

  private Uni<RelationChange> linked(WorkspaceId workspace, Card card,
      Board board, Card other, Authorship by) {
    if (other == null) {
      throw BoardError.invalidInput("O cartão relacionado precisa ser de"
          + " outro quadro do espaço de trabalho");
    }
    return BoardLookup.require(boards, workspace, other.board())
        .map(otherBoard -> RelationChange.link(card, board, other, otherBoard,
            by));
  }
}
