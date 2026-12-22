package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tira a etiqueta do catálogo do quadro, sobre a revisão do quadro que quem
 * pede leu; os cartões que a tinham deixam de mostrá-la, como no painel, que
 * a tira de todos os cartões.
 */
public final class RemoveBoardLabel {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  public record Command(WorkspaceId workspace, BoardId board, LabelId label,
      Revision expected, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final BoardPolicy policy;

  public RemoveBoardLabel(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<Board> execute(Command command) {
    BoardTarget target = new BoardTarget(command.workspace(), command.board(),
        Optional.of(command.expected()), command.request());
    return policy.apply(target, (read, by) -> Uni.createFrom()
        .item(read.removeLabel(command.label(), by)));
  }
}
