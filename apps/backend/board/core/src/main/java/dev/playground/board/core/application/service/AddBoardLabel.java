package dev.playground.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Color;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.LabelId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Acrescenta a etiqueta no fim do catálogo do quadro; a gravação tenta de novo
 * quando outro pedido grava o quadro antes.
 */
public final class AddBoardLabel {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  public record Command(WorkspaceId workspace, BoardId board, String name,
      Color color, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(color, "color");
      Objects.requireNonNull(request, "request");
    }
  }

  private final BoardPolicy policy;
  private final Supplier<LabelId> ids;

  public AddBoardLabel(Grants grants, Boards boards, Supplier<LabelId> ids,
      Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<BoardLabelView> execute(Command command) {
    LabelId label = ids.get();
    BoardTarget target = new BoardTarget(command.workspace(), command.board(),
        Optional.empty(), command.request());
    return policy
        .apply(target,
            (read, by) -> Uni.createFrom().item(
                read.addLabel(label, command.name(), command.color(), by)))
        .map(board -> new BoardLabelView(board,
            board.labels().require(label)));
  }
}
