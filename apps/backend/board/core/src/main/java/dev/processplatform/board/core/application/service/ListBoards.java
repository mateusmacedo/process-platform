package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Lista os quadros do workspace em páginas, pelo nome. */
public final class ListBoards {

  public static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(WorkspaceId workspace, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  /** Uma página; {@code nextCursor} é nulo na última. */
  public record Page(List<Board> boards, String nextCursor) {

    public Page {
      boards = List.copyOf(boards);
    }
  }

  private final Grants grants;
  private final Boards boards;

  public ListBoards(Grants grants, Boards boards) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
  }

  public Uni<Page> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> boards.list(command.workspace(),
            new Boards.Listing(command.cursor(), PAGE_SIZE)))
        .map(found -> new Page(found.boards(), found.nextCursor()));
  }
}
