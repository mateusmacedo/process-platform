package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.function.Supplier;

public final class CreateBoard {

  public record Command(WorkspaceId workspace, String name,
      CodePrefix codePrefix) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(codePrefix, "codePrefix");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Supplier<BoardId> ids;

  public CreateBoard(Grants grants, Boards boards, Supplier<BoardId> ids) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<Board> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.CREATE))
        .map(granted -> Board.create(ids.get(), command.workspace(),
            command.name(), command.codePrefix()))
        .flatMap(boards::create);
  }
}
