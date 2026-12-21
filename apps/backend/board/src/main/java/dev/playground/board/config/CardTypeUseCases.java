package dev.playground.board.config;

import java.time.Clock;

import dev.playground.board.core.application.service.AddCardType;
import dev.playground.board.core.application.service.ChangeCardType;
import dev.playground.board.core.application.service.ClearCardType;
import dev.playground.board.core.application.service.DefineCardTypeFields;
import dev.playground.board.core.application.service.EditCardType;
import dev.playground.board.core.application.service.RemoveCardType;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CardFieldsValidator;
import dev.playground.board.core.domain.port.out.CardTypes;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Grants;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** Os casos de uso dos tipos de cartão e do tipo de cada cartão. */
@ApplicationScoped
public class CardTypeUseCases {

  @Produces
  @ApplicationScoped
  AddCardType addCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Clock clock) {
    return new AddCardType(grants, boards, cardTypes,
        () -> new CardTypeId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  EditCardType editCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Clock clock) {
    return new EditCardType(grants, boards, cardTypes, clock);
  }

  @Produces
  @ApplicationScoped
  DefineCardTypeFields defineCardTypeFields(Grants grants, Boards boards,
      CardTypes cardTypes, Clock clock) {
    return new DefineCardTypeFields(grants, boards, cardTypes, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardType removeCardType(Grants grants, Boards boards,
      CardTypes cardTypes, Clock clock) {
    return new RemoveCardType(grants, boards, cardTypes, clock);
  }

  @Produces
  @ApplicationScoped
  ChangeCardType changeCardType(Grants grants, Boards boards, Cards cards,
      CardTypes cardTypes, CardFieldsValidator validator, Clock clock) {
    return new ChangeCardType(grants, boards, cards, cardTypes, validator,
        clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardType clearCardType(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardType(grants, boards, cards, clock);
  }
}
