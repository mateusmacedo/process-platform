package dev.processplatform.board.config;

import java.util.Map;
import java.time.Clock;

import dev.processplatform.board.core.application.service.AddBoardLabel;
import dev.processplatform.board.core.application.service.ChooseDoneColumn;
import dev.processplatform.board.core.application.service.ClearDoneColumn;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.DeleteBoard;
import dev.processplatform.board.core.application.service.DisableBoardRule;
import dev.processplatform.board.core.application.service.EditBoard;
import dev.processplatform.board.core.application.service.EditBoardLabel;
import dev.processplatform.board.core.application.service.EnableBoardRule;
import dev.processplatform.board.core.application.service.ListBoards;
import dev.processplatform.board.core.application.service.ListChanges;
import dev.processplatform.board.core.application.service.RemoveBoardLabel;
import dev.processplatform.board.core.application.service.ViewBoard;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Changes;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.persistence.TableName;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.AccessFailureCounter;
import dev.processplatform.rest.errors.RefusalCounter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container, divididos por capacidade nas classes
 * {@code *UseCases} deste pacote. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação inteira.
 */
@ApplicationScoped
public class UseCases {

  /** A medida dos pedidos parados porque o access não respondeu. */
  @Produces
  @ApplicationScoped
  AccessFailureCounter accessFailures() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return reason -> metrics.count(MetricLines.ACCESS_UNAVAILABLE, 1,
        Map.of("reason", reason));
  }

  /** A medida dos pedidos que a API responde com erro, por código. */
  @Produces
  @ApplicationScoped
  RefusalCounter refusals() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return refusal -> metrics.count(MetricLines.REQUEST_REFUSALS, 1,
        refusal.properties());
  }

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
  ListChanges listChanges(Grants grants, Changes changes) {
    return new ListChanges(grants, changes);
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
  DeleteBoard deleteBoard(Grants grants, Boards boards, Bindings bindings,
      Clock clock) {
    return new DeleteBoard(grants, boards, bindings, clock);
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
}
