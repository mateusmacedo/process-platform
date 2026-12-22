package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.AddCardBlocker;
import dev.processplatform.board.core.application.service.AddCardRelation;
import dev.processplatform.board.core.application.service.ClearCardParent;
import dev.processplatform.board.core.application.service.ListCardRelations;
import dev.processplatform.board.core.application.service.RemoveCardBlocker;
import dev.processplatform.board.core.application.service.RemoveCardRelation;
import dev.processplatform.board.core.application.service.SetCardParent;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** Os casos de uso dos vínculos do cartão: pai, bloqueadores e relações. */
@ApplicationScoped
public class CardLinkUseCases {

  @Produces
  @ApplicationScoped
  SetCardParent setCardParent(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new SetCardParent(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardParent clearCardParent(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardParent(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AddCardBlocker addCardBlocker(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddCardBlocker(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardBlocker removeCardBlocker(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new RemoveCardBlocker(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ListCardRelations listCardRelations(Grants grants, Boards boards,
      Cards cards) {
    return new ListCardRelations(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  AddCardRelation addCardRelation(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddCardRelation(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardRelation removeCardRelation(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new RemoveCardRelation(grants, boards, cards, clock);
  }
}
