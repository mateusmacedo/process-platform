package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Deixa o quadro sem coluna de conclusão. */
public final class ClearDoneColumn {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  private final BoardPolicy policy;

  public ClearDoneColumn(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<Board> execute(BoardTarget target) {
    Objects.requireNonNull(target, "target");
    return policy.apply(target,
        (read, by) -> Uni.createFrom().item(read.clearDoneColumn(by)));
  }
}
