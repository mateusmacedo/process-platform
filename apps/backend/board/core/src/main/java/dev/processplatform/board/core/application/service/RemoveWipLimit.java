package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Tira o limite de cartões da coluna. */
public final class RemoveWipLimit {

  public static final BoardPermission REQUIRED = ColumnPolicy.REQUIRED;

  private final ColumnPolicy policy;

  public RemoveWipLimit(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    this.policy = new ColumnPolicy(grants, boards, columns, clock);
  }

  public Uni<Column> execute(ColumnTarget target) {
    Objects.requireNonNull(target, "target");
    return policy.apply(target, (read, by) -> read.column().removeLimit(by));
  }
}
