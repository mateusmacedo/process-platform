package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.ArchiveCard;
import dev.processplatform.board.core.application.service.CopyCard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.EditCard;
import dev.processplatform.board.core.application.service.ListArchivedCards;
import dev.processplatform.board.core.application.service.ListCardActivity;
import dev.processplatform.board.core.application.service.ListCards;
import dev.processplatform.board.core.application.service.MoveCard;
import dev.processplatform.board.core.application.service.RestoreCard;
import dev.processplatform.board.core.application.service.RetryCapacityWait;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.application.service.ViewCard;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.Tasks;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Os casos de uso do cartão: lista, criação, edição, movimento, arquivo, cópia,
 * histórico e a nova tentativa da espera por vaga.
 */
@ApplicationScoped
public class CardUseCases {

  @Produces
  @ApplicationScoped
  ListCards listCards(Grants grants, Boards boards, Cards cards) {
    return new ListCards(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  CreateCard createCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Bindings bindings, Clock clock) {
    return new CreateCard(grants, boards, columns, cards, runStarts(bindings),
        () -> new CardId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ViewCard viewCard(Grants grants, Boards boards, Cards cards) {
    return new ViewCard(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  EditCard editCard(Grants grants, Boards boards, Cards cards,
      CardTypes cardTypes, CardFieldsValidator validator, Clock clock) {
    return new EditCard(grants, boards, cards, cardTypes, validator, clock);
  }

  @Produces
  @ApplicationScoped
  MoveCard moveCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Bindings bindings, Tasks tasks, Clock clock) {
    return new MoveCard(grants, boards, columns, cards, runStarts(bindings),
        tasks, clock);
  }

  @Produces
  @ApplicationScoped
  ArchiveCard archiveCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new ArchiveCard(grants, boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RestoreCard restoreCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new RestoreCard(grants, boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  CopyCard copyCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Bindings bindings, Clock clock) {
    return new CopyCard(grants, boards, columns, cards, bindings,
        () -> new CardId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  RetryCapacityWait retryCapacityWait(Grants grants, Boards boards,
      Cards cards, CapacityWaits waits, BoardConfig config, Clock clock) {
    return new RetryCapacityWait(grants, boards, cards, waits,
        config.capacityWaitTimeout(), clock);
  }

  @Produces
  @ApplicationScoped
  ListArchivedCards listArchivedCards(Grants grants, Boards boards,
      Cards cards) {
    return new ListArchivedCards(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  ListCardActivity listCardActivity(Grants grants, Cards cards,
      CardActivities activities) {
    return new ListCardActivity(grants, cards, activities);
  }

  private static RunStarts runStarts(Bindings bindings) {
    return new RunStarts(bindings, () -> new RunId(Ids.newId()));
  }
}
