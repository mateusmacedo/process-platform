package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.Optional;

/**
 * Muda o nome, o prefixo do código, as regras ou a coluna de conclusão do
 * quadro, sobre a revisão que quem pede leu; o que vem vazio fica como está.
 */
public final class ConfigureBoard {

  /**
   * NOTE: {@code doneColumn} vazio mantém a coluna de conclusão; com um vazio
   * dentro, o quadro fica sem ela.
   */
  public record Command(WorkspaceId workspace, BoardId board,
      Revision expected, Optional<String> name,
      Optional<CodePrefix> codePrefix, Optional<BoardRules> rules,
      Optional<Optional<ColumnId>> doneColumn) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(codePrefix, "codePrefix");
      Objects.requireNonNull(rules, "rules");
      Objects.requireNonNull(doneColumn, "doneColumn");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;

  public ConfigureBoard(Grants grants, Boards boards, Columns columns) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
  }

  public Uni<Board> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .invoke(read -> read.revision().requireMatches(command.expected(),
            "O quadro"))
        .call(read -> requireDoneCandidate(command))
        .flatMap(read -> save(read, changed(read, command)));
  }

  private Uni<Void> requireDoneCandidate(Command command) {
    Optional<ColumnId> chosen = command.doneColumn().flatMap(done -> done);
    if (chosen.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    return columns.of(command.workspace(), command.board())
        .invoke(found -> new BoardColumns(found)
            .requireDoneCandidate(chosen.get()))
        .replaceWithVoid();
  }

  private Uni<Board> save(Board read, Board changed) {
    if (changed.equals(read)) {
      return Uni.createFrom().item(read);
    }
    return boards.save(read, changed);
  }

  private static Board changed(Board read, Command command) {
    Board board = read;
    if (command.name().isPresent()) {
      board = board.renamed(command.name().get());
    }
    if (command.codePrefix().isPresent()) {
      board = board.withCodePrefix(command.codePrefix().get());
    }
    if (command.rules().isPresent()) {
      board = board.withRules(command.rules().get());
    }
    if (command.doneColumn().isPresent()) {
      board = board.withDoneColumn(command.doneColumn().get());
    }
    return board;
  }
}
