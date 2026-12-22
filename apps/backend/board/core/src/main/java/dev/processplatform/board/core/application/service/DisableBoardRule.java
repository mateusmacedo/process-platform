package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Desliga uma regra do quadro. */
public final class DisableBoardRule {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  public record Command(BoardTarget target, BoardRule rule) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(rule, "rule");
    }
  }

  private final BoardPolicy policy;

  public DisableBoardRule(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<Board> execute(Command command) {
    return policy.apply(command.target(), (read, by) -> Uni.createFrom()
        .item(read.disableRule(command.rule(), by)));
  }
}
