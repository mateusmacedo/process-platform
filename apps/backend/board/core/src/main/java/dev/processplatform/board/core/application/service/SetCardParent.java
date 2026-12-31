package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardNesting;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Põe o cartão sob um pai do mesmo quadro, ou o troca de pai. Recusa o próprio
 * cartão, o pai que não existe ou é de outro quadro e o pai que descende do
 * cartão, porque fecharia um ciclo. O pai novo ganha o filho na contagem, e o
 * de antes o perde, na mesma gravação do cartão.
 */
public final class SetCardParent {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, CardId parent) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(parent, "parent");
    }
  }

  private final CardPolicy policy;
  private final Cards cards;

  public SetCardParent(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    WorkspaceId workspace = command.target().workspace();
    return policy.nested(command.target(),
        (card, board, by) -> cards.find(workspace, command.parent())
            .flatMap(parent -> nested(workspace, card, parent, by)));
  }

  private Uni<CardPolicy.Nesting> nested(WorkspaceId workspace, Card card,
      Card parent, Authorship by) {
    if (parent == null) {
      throw BoardError
          .invalidInput("O pai precisa ser um cartão do mesmo quadro");
    }
    Change<Card> unchecked = CardNesting.nestUnder(card, parent,
        Optional.empty(), by);
    if (unchecked.isEmpty()) {
      return Uni.createFrom().item(CardPolicy.Nesting.none(card));
    }
    List<Card> path = new ArrayList<>();
    return CardGraph
        .descendsFrom(cards, workspace, parent, card.id(), path)
        .flatMap(cycle -> {
          if (Boolean.TRUE.equals(cycle)) {
            throw CardNesting.refuseParentCycle(card, parent);
          }
          CardGraph.requireCheckable(path);
          return current(workspace, card);
        })
        .map(current -> nesting(card, parent, current, path, by));
  }

  private Uni<Optional<Card>> current(WorkspaceId workspace, Card card) {
    if (card.parent().isEmpty()) {
      return Uni.createFrom().item(Optional.empty());
    }
    return cards.find(workspace, card.parent().get())
        .map(Optional::ofNullable);
  }

  private static CardPolicy.Nesting nesting(Card card, Card parent,
      Optional<Card> current, List<Card> path, Authorship by) {
    List<Card> parents = new ArrayList<>();
    current
        .ifPresent(previous -> parents.add(previous.childLeft(card.column())));
    parents.add(parent.childEntered(card.column()));
    return new CardPolicy.Nesting(
        CardNesting.nestUnder(card, parent, current, by),
        parents, path);
  }
}
