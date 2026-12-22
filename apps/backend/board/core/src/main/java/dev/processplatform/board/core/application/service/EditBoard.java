package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Muda o texto do quadro, o nome ou o prefixo do código, sobre a revisão que
 * quem pede leu; o que vem vazio fica como está, e sem mudança nada é gravado.
 */
public final class EditBoard {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  public record Command(WorkspaceId workspace, BoardId board,
      Revision expected, Optional<String> name,
      Optional<CodePrefix> codePrefix, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(codePrefix, "codePrefix");
      Objects.requireNonNull(request, "request");
    }
  }

  private final BoardPolicy policy;

  public EditBoard(Grants grants, Boards boards, Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
  }

  public Uni<Board> execute(Command command) {
    BoardTarget target = new BoardTarget(command.workspace(), command.board(),
        Optional.of(command.expected()), command.request());
    return policy.apply(target,
        (read, by) -> Uni.createFrom().item(edited(read, command, by)));
  }

  private static Change<Board> edited(Board read, Command command,
      Authorship by) {
    Change<Board> change = Change.none(read);
    if (command.name().isPresent()) {
      change = change.andThen(board -> board.rename(command.name().get(), by));
    }
    if (command.codePrefix().isPresent()) {
      change = change.andThen(
          board -> board.changeCodePrefix(command.codePrefix().get(), by));
    }
    return change;
  }
}
