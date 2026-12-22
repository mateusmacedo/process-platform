package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Muda a coluna de lugar no quadro.
 *
 * <p>
 * NOTE: {@code index} conta as colunas sem a que muda de lugar, como o painel
 * move colunas; fora da faixa, ela vai para a ponta mais próxima.
 */
public final class RepositionColumn {

  public static final BoardPermission REQUIRED = ColumnPolicy.REQUIRED;

  public record Command(ColumnTarget target, int index) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final ColumnPolicy policy;

  public RepositionColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    this.policy = new ColumnPolicy(grants, boards, columns, clock);
  }

  public Uni<Column> execute(Command command) {
    return policy.apply(command.target(), (read, by) -> {
      Position target = read.columns().at(read.column().id(), command.index());
      return read.column().reposition(target, by);
    });
  }
}
