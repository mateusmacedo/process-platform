package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.WipLimit;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Põe ou troca o limite de cartões da coluna. A coluna de conclusão não usa
 * limite, e o limite não pode ficar abaixo dos cartões que a coluna já tem.
 */
public final class SetWipLimit {

  public static final BoardPermission REQUIRED = ColumnPolicy.REQUIRED;

  public record Command(ColumnTarget target, WipLimit limit) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(limit, "limit");
    }
  }

  private final ColumnPolicy policy;

  public SetWipLimit(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    this.policy = new ColumnPolicy(grants, boards, columns, clock);
  }

  public Uni<Column> execute(Command command) {
    return policy.apply(command.target(), (read, by) -> {
      read.board().requireLimitAllowed(read.column().id());
      return read.column().limitTo(command.limit(), by);
    });
  }
}
