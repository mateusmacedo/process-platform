package dev.processplatform.board.core.domain.model;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.CardFact.CardAssigned;
import dev.processplatform.board.core.domain.model.CardFact.CardUnassigned;

/**
 * O responsável pelo cartão, pelo ID interno da pessoa, que participava do
 * workspace quando foi escolhida; quem sai do workspace continua no cartão
 * até alguém tirar ou trocar o responsável, porque o cartão não sabe da saída.
 */
public final class CardAssignment {

  private CardAssignment() {
  }

  /**
   * Põe como responsável o membro do workspace que o {@code access} confirmou
   * na hora do comando; o mesmo responsável não muda nada.
   */
  public static Change<Card> assignTo(Card card, WorkspaceMember member,
      Authorship by) {
    if (!member.workspace().equals(by.workspace())) {
      throw new IllegalArgumentException(
          "o responsável participa de outro workspace: "
              + member.person().value());
    }
    if (card.assignee().equals(Optional.of(member.person()))) {
      return Change.none(card);
    }
    return Change.of(card.withAssignee(Optional.of(member.person())),
        new CardAssigned(by.occurrence(card.id().value()),
            member.person().value(), member.name()));
  }

  /** Tira o responsável, também o que já saiu do workspace. */
  public static Change<Card> unassign(Card card, Authorship by) {
    if (card.assignee().isEmpty()) {
      return Change.none(card);
    }
    return Change.of(card.withAssignee(Optional.empty()),
        new CardUnassigned(by.occurrence(card.id().value()),
            card.assignee().get().value()));
  }
}
