package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.EditColumn;
import dev.processplatform.board.core.application.service.HideColumn;
import dev.processplatform.board.core.application.service.LockColumn;
import dev.processplatform.board.core.application.service.RemoveColumn;
import dev.processplatform.board.core.application.service.RemoveWipLimit;
import dev.processplatform.board.core.application.service.RepositionColumn;
import dev.processplatform.board.core.application.service.SetWipLimit;
import dev.processplatform.board.core.application.service.ShowColumn;
import dev.processplatform.board.core.application.service.UnlockColumn;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** Os casos de uso das colunas do quadro. */
@ApplicationScoped
public class ColumnUseCases {

  @Produces
  @ApplicationScoped
  AddColumn addColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new AddColumn(grants, boards, columns,
        () -> new ColumnId(Ids.newId()),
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
      Bindings bindings, Clock clock) {
    return new RemoveColumn(grants, boards, columns, bindings, clock);
  }
}
