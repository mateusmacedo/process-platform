package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Trava a coluna: nenhum cartão entra, sai ou muda de lugar nela. */
public final class LockColumn {

  public static final BoardPermission REQUIRED = ColumnPolicy.REQUIRED;

  private final ColumnPolicy policy;

  public LockColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    this.policy = new ColumnPolicy(grants, boards, columns, clock);
  }

  public Uni<Column> execute(ColumnTarget target) {
    Objects.requireNonNull(target, "target");
    return policy.apply(target, (read, by) -> read.column().lock(by));
  }
}
