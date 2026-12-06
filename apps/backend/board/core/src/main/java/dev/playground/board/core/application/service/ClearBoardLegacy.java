package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/** Tira do quadro um campo de transição (ADR 0028). */
public final class ClearBoardLegacy {

  public record Command(BoardTarget target, LegacyField field) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(field, "field");
    }
  }

  private final BoardPolicy policy;

  public ClearBoardLegacy(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<Board> execute(Command command) {
    return policy.apply(command.target(), (read, by) -> Uni.createFrom()
        .item(read.clearLegacy(command.field(), by)));
  }
}
