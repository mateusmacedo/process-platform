package dev.playground.board.adapters.out.persistence;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (revisão conferida e nome único no workspace); a
 * gravação de verdade é testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryBoards implements Boards {

  private static final Comparator<Board> BY_NAME = Comparator
      .comparing(Board::nameKey).thenComparing(board -> board.id().value());

  private final Map<String, Board> stored = new ConcurrentHashMap<>();
  private final InMemoryReceipts receipts;

  InMemoryBoards(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  public void clear() {
    stored.clear();
  }

  public void put(Board board) {
    stored.put(key(board.workspace(), board.id()), board);
  }

  public Board get(WorkspaceId workspace, BoardId id) {
    return stored.get(key(workspace, id));
  }

  @Override
  public Uni<Board> find(WorkspaceId workspace, BoardId id) {
    return Uni.createFrom().item(() -> stored.get(key(workspace, id)));
  }

  @Override
  public Uni<Board> create(Change<Board> creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      Board board = creation.state();
      requireFreeName(board);
      Board saved = revised(board);
      put(saved);
      receipts.record(board.workspace(), context, Outcome.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Board> save(Board read, Change<Board> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Board changed = change.state();
      requireUnchanged(read);
      requireFreeName(changed);
      Board saved = revised(changed);
      put(saved);
      receipts.record(changed.workspace(), context, Outcome.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(Change<Board> deletion, CommandContext context) {
    return Uni.createFrom().item(() -> {
      Board board = deletion.state();
      requireUnchanged(board);
      stored.remove(key(board.workspace(), board.id()));
      receipts.record(board.workspace(), context, Outcome.DELETED, null,
          deletion.facts());
      return null;
    });
  }

  // NOTE: o cursor é o id do último quadro da página.
  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<Board> ordered = inWorkspace(workspace);
      int start = listing.cursor() == null
          ? 0
          : positionAfter(ordered, listing.cursor());
      int end = Math.min(start + listing.limit(), ordered.size());
      String next = end < ordered.size()
          ? ordered.get(end - 1).id().value()
          : null;
      return new Results(ordered.subList(start, end), next);
    });
  }

  private List<Board> inWorkspace(WorkspaceId workspace) {
    List<Board> found = new ArrayList<>();
    for (Board board : stored.values()) {
      if (board.workspace().equals(workspace)) {
        found.add(board);
      }
    }
    found.sort(BY_NAME);
    return found;
  }

  private static int positionAfter(List<Board> ordered, String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).id().value().equals(cursor)) {
        return index + 1;
      }
    }
    throw BoardError.invalidInput("Cursor da lista de quadros inválido");
  }

  private void requireUnchanged(Board read) {
    Board current = stored.get(key(read.workspace(), read.id()));
    if (current == null || !current.revision().equals(read.revision())) {
      throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
    }
  }

  private void requireFreeName(Board board) {
    for (Board other : inWorkspace(board.workspace())) {
      boolean sameName = other.nameKey().equals(board.nameKey());
      if (sameName && !other.id().equals(board.id())) {
        throw BoardError.conflict("Já existe um quadro com este nome");
      }
    }
  }

  private static Board revised(Board board) {
    return new Board(board.id(), board.workspace(), board.name(),
        board.codePrefix(), board.rules(), board.doneColumn(), board.labels(),
        board.nextNumber(), board.cardCount(), board.revision().next(),
        board.legacy());
  }

  private static String key(WorkspaceId workspace, BoardId id) {
    return workspace.value() + "/" + id.value();
  }
}
