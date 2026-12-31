package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.ArrayList;
import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardBlocking;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Faz um cartão do mesmo quadro bloquear o cartão. Recusa o próprio cartão, o
 * que não existe ou é de outro quadro e o que já depende do cartão, direto ou
 * por uma cadeia de bloqueadores, porque a dependência fecharia um ciclo.
 */
public final class AddCardBlocker {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, CardId blocker) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(blocker, "blocker");
    }
  }

  private final CardPolicy policy;
  private final Cards cards;

  public AddCardBlocker(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    WorkspaceId workspace = command.target().workspace();
    return policy.nested(command.target(),
        (card, board, by) -> cards.find(workspace, command.blocker())
            .flatMap(blocker -> blocked(workspace, card, blocker, by)));
  }

  private Uni<CardPolicy.Nesting> blocked(WorkspaceId workspace, Card card,
      Card blocker, Authorship by) {
    if (blocker == null) {
      throw BoardError
          .invalidInput("O bloqueador precisa ser um cartão do mesmo quadro");
    }
    Change<Card> change = CardBlocking.addBlocker(card, blocker, by);
    if (change.isEmpty()) {
      return Uni.createFrom().item(CardPolicy.Nesting.none(card));
    }
    List<Card> path = new ArrayList<>();
    return CardGraph.dependsOn(cards, workspace, blocker, card.id(), path)
        .map(cycle -> {
          if (Boolean.TRUE.equals(cycle)) {
            throw CardBlocking.refuseBlockerCycle(card, blocker);
          }
          return new CardPolicy.Nesting(change, List.of(),
              CardGraph.requireCheckable(path));
        });
  }
}
