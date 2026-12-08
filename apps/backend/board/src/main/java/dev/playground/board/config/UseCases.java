package dev.playground.board.config;

import dev.playground.board.core.application.service.AddBoardLabel;
import dev.playground.board.core.application.service.ChooseDoneColumn;
import dev.playground.board.core.application.service.ClearBoardLegacy;
import dev.playground.board.core.application.service.ClearDoneColumn;
import dev.playground.board.core.application.service.CreateBoard;
import dev.playground.board.core.application.service.DeleteBoard;
import dev.playground.board.core.application.service.DisableBoardRule;
import dev.playground.board.core.application.service.EditBoard;
import dev.playground.board.core.application.service.EditBoardLabel;
import dev.playground.board.core.application.service.EnableBoardRule;
import dev.playground.board.core.application.service.ListBoards;
import dev.playground.board.core.application.service.RemoveBoardLabel;
import dev.playground.board.core.application.service.StoreBoardLegacy;
import dev.playground.board.core.application.service.ViewBoard;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.LabelId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CardTypes;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import dev.playground.board.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container, divididos por capacidade nas classes
 * {@code *UseCases} deste pacote. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação inteira.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(BoardConfig config) {
    return new TableName(config.tableName());
  }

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
    return new CreateBoard(grants, boards, () -> new BoardId(Ids.newId()),
        clock);
  }

  @Produces
  @ApplicationScoped
  ViewBoard viewBoard(Grants grants, Boards boards, Columns columns,
      CardTypes cardTypes) {
    return new ViewBoard(grants, boards, columns, cardTypes);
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
  AddBoardLabel addBoardLabel(Grants grants, Boards boards, Clock clock) {
    return new AddBoardLabel(grants, boards, () -> new LabelId(Ids.newId()),
        clock);
  }

  @Produces
  @ApplicationScoped
  EditBoardLabel editBoardLabel(Grants grants, Boards boards, Clock clock) {
    return new EditBoardLabel(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveBoardLabel removeBoardLabel(Grants grants, Boards boards,
      Clock clock) {
    return new RemoveBoardLabel(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  StoreBoardLegacy storeBoardLegacy(Grants grants, Boards boards,
      Clock clock) {
    return new StoreBoardLegacy(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearBoardLegacy clearBoardLegacy(Grants grants, Boards boards,
      Clock clock) {
    return new ClearBoardLegacy(grants, boards, clock);
  }
}
