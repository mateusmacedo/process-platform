package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.LegacyValue;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/**
 * Guarda no quadro o valor de um campo de transição que o motor de processos
 * do painel mandou, sem ler (ADR 0028).
 */
public final class StoreBoardLegacy {

  public record Command(BoardTarget target, LegacyValue value) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(value, "value");
    }
  }

  private final BoardPolicy policy;

  public StoreBoardLegacy(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<Board> execute(Command command) {
    return policy.apply(command.target(), (read, by) -> Uni.createFrom()
        .item(read.storeLegacy(command.value(), by)));
  }
}
