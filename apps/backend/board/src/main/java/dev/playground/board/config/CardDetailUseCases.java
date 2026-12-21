package dev.playground.board.config;

import java.time.Clock;

import dev.playground.board.core.application.service.AddCardLabel;
import dev.playground.board.core.application.service.AddChecklistItem;
import dev.playground.board.core.application.service.AssignCard;
import dev.playground.board.core.application.service.CheckChecklistItem;
import dev.playground.board.core.application.service.ClearCardDue;
import dev.playground.board.core.application.service.CompleteCardDue;
import dev.playground.board.core.application.service.ConvertChecklistItem;
import dev.playground.board.core.application.service.RemoveCardLabel;
import dev.playground.board.core.application.service.RemoveChecklistItem;
import dev.playground.board.core.application.service.ReopenCardDue;
import dev.playground.board.core.application.service.SetCardDue;
import dev.playground.board.core.application.service.UnassignCard;
import dev.playground.board.core.application.service.UncheckChecklistItem;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ChecklistItemId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import dev.playground.board.core.domain.port.out.People;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Os casos de uso dos detalhes do cartão: etiquetas, prazo, responsável e
 * checklist.
 */
@ApplicationScoped
public class CardDetailUseCases {

  @Produces
  @ApplicationScoped
  AddCardLabel addCardLabel(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddCardLabel(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardLabel removeCardLabel(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new RemoveCardLabel(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  SetCardDue setCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new SetCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardDue clearCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AssignCard assignCard(Grants grants, People people, Boards boards,
      Cards cards, Clock clock) {
    return new AssignCard(grants, people, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  UnassignCard unassignCard(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new UnassignCard(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  CompleteCardDue completeCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new CompleteCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ReopenCardDue reopenCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ReopenCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AddChecklistItem addChecklistItem(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddChecklistItem(grants, boards, cards,
        () -> new ChecklistItemId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  CheckChecklistItem checkChecklistItem(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new CheckChecklistItem(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  UncheckChecklistItem uncheckChecklistItem(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new UncheckChecklistItem(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveChecklistItem removeChecklistItem(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new RemoveChecklistItem(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ConvertChecklistItem convertChecklistItem(Grants grants, Boards boards,
      Columns columns, Cards cards, Clock clock) {
    return new ConvertChecklistItem(grants, boards, columns, cards,
        () -> new CardId(Ids.newId()), clock);
  }
}
