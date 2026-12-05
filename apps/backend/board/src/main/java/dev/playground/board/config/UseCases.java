package dev.playground.board.config;

import dev.playground.board.core.application.service.AddColumn;
import dev.playground.board.core.application.service.ConfigureBoard;
import dev.playground.board.core.application.service.ConfigureColumn;
import dev.playground.board.core.application.service.CreateBoard;
import dev.playground.board.core.application.service.CreateCard;
import dev.playground.board.core.application.service.DeleteBoard;
import dev.playground.board.core.application.service.EditCard;
import dev.playground.board.core.application.service.ListBoards;
import dev.playground.board.core.application.service.ListCards;
import dev.playground.board.core.application.service.RemoveColumn;
import dev.playground.board.core.application.service.ViewBoard;
import dev.playground.board.core.application.service.ViewCard;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.util.UUID;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação inteira.
 */
@ApplicationScoped
public class UseCases {

  @Produces
  @ApplicationScoped
  ListBoards listBoards(Grants grants, Boards boards) {
    return new ListBoards(grants, boards);
  }

  @Produces
  @ApplicationScoped
  CreateBoard createBoard(Grants grants, Boards boards) {
    return new CreateBoard(grants, boards, () -> new BoardId(newId()));
  }

  @Produces
  @ApplicationScoped
  ViewBoard viewBoard(Grants grants, Boards boards, Columns columns) {
    return new ViewBoard(grants, boards, columns);
  }

  @Produces
  @ApplicationScoped
  ConfigureBoard configureBoard(Grants grants, Boards boards,
      Columns columns) {
    return new ConfigureBoard(grants, boards, columns);
  }

  @Produces
  @ApplicationScoped
  DeleteBoard deleteBoard(Grants grants, Boards boards) {
    return new DeleteBoard(grants, boards);
  }

  @Produces
  @ApplicationScoped
  AddColumn addColumn(Grants grants, Boards boards, Columns columns) {
    return new AddColumn(grants, boards, columns,
        () -> new ColumnId(newId()));
  }

  @Produces
  @ApplicationScoped
  ConfigureColumn configureColumn(Grants grants, Boards boards,
      Columns columns) {
    return new ConfigureColumn(grants, boards, columns);
  }

  @Produces
  @ApplicationScoped
  RemoveColumn removeColumn(Grants grants, Boards boards, Columns columns) {
    return new RemoveColumn(grants, boards, columns);
  }

  @Produces
  @ApplicationScoped
  ListCards listCards(Grants grants, Boards boards, Cards cards) {
    return new ListCards(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  CreateCard createCard(Grants grants, Boards boards, Columns columns,
      Cards cards) {
    return new CreateCard(grants, boards, columns, cards,
        () -> new CardId(newId()));
  }

  @Produces
  @ApplicationScoped
  ViewCard viewCard(Grants grants, Boards boards, Cards cards) {
    return new ViewCard(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  EditCard editCard(Grants grants, Boards boards, Cards cards) {
    return new EditCard(grants, boards, cards);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
