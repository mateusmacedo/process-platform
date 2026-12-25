package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.WriteRecorder.Effect;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.port.out.Boards;
import io.smallrye.mutiny.Uni;

/** Segue o contrato da porta: revisão conferida e nome único no workspace. */
public class InMemoryBoards implements Boards {

  private static final Comparator<Board> BY_NAME = Comparator
      .comparing(Board::nameKey).thenComparing(board -> board.id().value());

  private final Map<WorkspaceId, Map<BoardId, Board>> stored = new LinkedHashMap<>();
  private final WriteRecorder recorder;
  private Runnable interference = () -> {
  };
  private int saves;
  private final List<WriteDispute> disputes = new ArrayList<>();

  public InMemoryBoards(WriteRecorder recorder) {
    this.recorder = recorder;
  }

  public void clear() {
    stored.clear();
    disputes.clear();
  }

  /** Outro pedido que grava logo antes de cada gravação de quadro. */
  public void interfere(Runnable change) {
    interference = change;
  }

  public int saves() {
    return saves;
  }

  public void put(Board board) {
    of(board.workspace()).put(board.id(), board);
  }

  public Board get(WorkspaceId workspace, BoardId id) {
    return of(workspace).get(id);
  }

  /** As disputas de gravação que os comandos contaram, na ordem. */
  public List<WriteDispute> disputes() {
    return List.copyOf(disputes);
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    disputes.add(dispute);
  }

  @Override
  public Uni<Board> find(WorkspaceId workspace, BoardId id) {
    return Uni.createFrom().item(() -> of(workspace).get(id));
  }

  @Override
  public Uni<Board> create(Change<Board> creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      requireFreeName(creation.state());
      Board saved = withNextRevision(creation.state());
      put(saved);
      recorder.commit(saved.workspace(), context, Effect.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Board> save(Board read, Change<Board> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      interference.run();
      Board current = of(read.workspace()).get(read.id());
      if (current == null || !current.revision().equals(read.revision())) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      requireFreeName(change.state());
      Board saved = withNextRevision(change.state());
      put(saved);
      recorder.commit(saved.workspace(), context, Effect.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(Change<Board> deletion, CommandContext context) {
    return Uni.createFrom().item(() -> {
      Board board = deletion.state();
      Board current = of(board.workspace()).get(board.id());
      if (current == null || !current.revision().equals(board.revision())) {
        throw BoardError.preconditionFailed("O quadro mudou desde a leitura");
      }
      of(board.workspace()).remove(board.id());
      recorder.commit(board.workspace(), context, Effect.DELETED, null,
          deletion.facts());
      return null;
    });
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> page(workspace, listing));
  }

  private Results page(WorkspaceId workspace, Listing listing) {
    List<Board> ordered = new ArrayList<>(of(workspace).values());
    ordered.sort(BY_NAME);
    int start = listing.cursor() == null
        ? 0
        : positionAfter(ordered, listing.cursor());
    int end = Math.min(start + listing.limit(), ordered.size());
    String next = end < ordered.size()
        ? ordered.get(end - 1).id().value()
        : null;
    return new Results(ordered.subList(start, end), next);
  }

  private static int positionAfter(List<Board> ordered, String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).id().value().equals(cursor)) {
        return index + 1;
      }
    }
    throw BoardError.invalidInput("Cursor da lista de quadros inválido");
  }

  private void requireFreeName(Board board) {
    for (Board other : of(board.workspace()).values()) {
      boolean sameName = other.nameKey().equals(board.nameKey());
      if (sameName && !other.id().equals(board.id())) {
        throw BoardError.conflict("Já existe um quadro com este nome");
      }
    }
  }

  private static Board withNextRevision(Board board) {
    return new Board(board.id(), board.workspace(), board.name(),
        board.codePrefix(), board.rules(), board.doneColumn(), board.labels(),
        board.nextNumber(), board.cardCount(), board.revision().next());
  }

  private Map<BoardId, Board> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
