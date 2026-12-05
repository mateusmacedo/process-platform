package dev.playground.board.config;

import dev.playground.board.core.application.service.AddColumn;
import dev.playground.board.core.application.service.ChooseDoneColumn;
import dev.playground.board.core.application.service.ClearDoneColumn;
import dev.playground.board.core.application.service.CreateBoard;
import dev.playground.board.core.application.service.CreateCard;
import dev.playground.board.core.application.service.DeleteBoard;
import dev.playground.board.core.application.service.DisableBoardRule;
import dev.playground.board.core.application.service.EditBoard;
import dev.playground.board.core.application.service.EditCard;
import dev.playground.board.core.application.service.EditColumn;
import dev.playground.board.core.application.service.EnableBoardRule;
import dev.playground.board.core.application.service.HideColumn;
import dev.playground.board.core.application.service.ListBoards;
import dev.playground.board.core.application.service.ListCards;
import dev.playground.board.core.application.service.LockColumn;
import dev.playground.board.core.application.service.MoveCard;
import dev.playground.board.core.application.service.RemoveColumn;
import dev.playground.board.core.application.service.RemoveWipLimit;
import dev.playground.board.core.application.service.RepositionColumn;
import dev.playground.board.core.application.service.SetWipLimit;
import dev.playground.board.core.application.service.ShowColumn;
import dev.playground.board.core.application.service.UnlockColumn;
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
import jakarta.inject.Singleton;
import java.time.Clock;
import java.util.UUID;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação inteira.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  ListBoards listBoards(Grants grants, Boards boards) {
    return new ListBoards(grants, boards);
  }

  @Produces
  @ApplicationScoped
  CreateBoard createBoard(Grants grants, Boards boards, Clock clock) {
    return new CreateBoard(grants, boards, () -> new BoardId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ViewBoard viewBoard(Grants grants, Boards boards, Columns columns) {
    return new ViewBoard(grants, boards, columns);
  }

  @Produces
  @ApplicationScoped
  EditBoard editBoard(Grants grants, Boards boards, Clock clock) {
    return new EditBoard(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  ChooseDoneColumn chooseDoneColumn(Grants grants, Boards boards,
      Columns columns, Clock clock) {
    return new ChooseDoneColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  ClearDoneColumn clearDoneColumn(Grants grants, Boards boards, Clock clock) {
    return new ClearDoneColumn(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  EnableBoardRule enableBoardRule(Grants grants, Boards boards, Clock clock) {
    return new EnableBoardRule(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  DisableBoardRule disableBoardRule(Grants grants, Boards boards, Clock clock) {
    return new DisableBoardRule(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  DeleteBoard deleteBoard(Grants grants, Boards boards, Clock clock) {
    return new DeleteBoard(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  AddColumn addColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new AddColumn(grants, boards, columns, () -> new ColumnId(newId()),
        clock);
  }

  @Produces
  @ApplicationScoped
  EditColumn editColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new EditColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  RepositionColumn repositionColumn(Grants grants, Boards boards,
      Columns columns, Clock clock) {
    return new RepositionColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  SetWipLimit setWipLimit(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new SetWipLimit(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveWipLimit removeWipLimit(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new RemoveWipLimit(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  LockColumn lockColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new LockColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  UnlockColumn unlockColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new UnlockColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  HideColumn hideColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new HideColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  ShowColumn showColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new ShowColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveColumn removeColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new RemoveColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  ListCards listCards(Grants grants, Boards boards, Cards cards) {
    return new ListCards(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  CreateCard createCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new CreateCard(grants, boards, columns, cards,
        () -> new CardId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ViewCard viewCard(Grants grants, Boards boards, Cards cards) {
    return new ViewCard(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  EditCard editCard(Grants grants, Boards boards, Cards cards, Clock clock) {
    return new EditCard(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  MoveCard moveCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Clock clock) {
    return new MoveCard(grants, boards, columns, cards, clock);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
