package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Exclui o quadro sem cartões, sobre a revisão que quem pede leu. O quadro
 * com vínculo por evento em uso recusa: a exclusão deixaria o {@code run}
 * inscrito no evento e o processo preso ao vínculo que sumiu.
 */
public final class DeleteBoard {

  public static final BoardPermission REQUIRED = BoardPermission.DELETE;

  public record Command(WorkspaceId workspace, BoardId board,
      Revision expected, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Bindings bindings;
  private final Clock clock;

  public DeleteBoard(Grants grants, Boards boards, Bindings bindings,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(read -> delete(read, command, context)));
  }

  private Uni<Void> delete(Board read, Command command,
      CommandContext context) {
    read.revision().requireMatches(command.expected(), "O quadro");
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return bindings.current(command.workspace(), read.id())
        .invoke(current -> new BoardBindings(current).requireNoEventStart())
        .flatMap(current -> boards.delete(read.delete(by), context));
  }
}
