package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Muda o nome ou a cor da etiqueta do catálogo, sobre a revisão do quadro que
 * quem pede leu; o que vem vazio fica como está, e sem mudança nada é gravado.
 */
public final class EditBoardLabel {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  public record Command(WorkspaceId workspace, BoardId board, LabelId label,
      Revision expected, Optional<String> name, Optional<Color> color,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(color, "color");
      Objects.requireNonNull(request, "request");
    }
  }

  private final BoardPolicy policy;

  public EditBoardLabel(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<BoardLabelView> execute(Command command) {
    BoardTarget target = new BoardTarget(command.workspace(), command.board(),
        Optional.of(command.expected()), command.request());
    return policy
        .apply(target,
            (read, by) -> Uni.createFrom().item(edited(read, command, by)))
        .map(board -> new BoardLabelView(board,
            board.labels().require(command.label())));
  }

  private static Change<Board> edited(Board read, Command command,
      Authorship by) {
    read.labels().require(command.label());
    Change<Board> change = Change.none(read);
    if (command.name().isPresent()) {
      change = change.andThen(board -> board.renameLabel(command.label(),
          command.name().get(), by));
    }
    if (command.color().isPresent()) {
      change = change.andThen(board -> board.recolorLabel(command.label(),
          command.color().get(), by));
    }
    return change;
  }
}
