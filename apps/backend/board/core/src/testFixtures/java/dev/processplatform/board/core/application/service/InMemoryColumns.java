package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.Revision;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.WriteRecorder.Effect;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/** Segue o contrato da porta: revisão conferida e ocupação zero ao remover. */
public class InMemoryColumns implements Columns {

  private final Map<WorkspaceId, Map<ColumnId, Column>> stored = new LinkedHashMap<>();
  private final WriteRecorder recorder;
  private Runnable interference = () -> {
  };
  private int saves;

  public InMemoryColumns(WriteRecorder recorder) {
    this.recorder = recorder;
  }

  public void clear() {
    stored.clear();
  }

  /** Outro pedido que grava logo antes de cada gravação de coluna. */
  public void interfere(Runnable change) {
    interference = change;
  }

  public int saves() {
    return saves;
  }

  public void put(WorkspaceId workspace, Column column) {
    of(workspace).put(column.id(), column);
  }

  public Column get(WorkspaceId workspace, ColumnId id) {
    return of(workspace).get(id);
  }

  @Override
  public Uni<List<Column>> of(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> {
      List<Column> found = new ArrayList<>();
      for (Column column : of(workspace).values()) {
        if (column.board().equals(board)) {
          found.add(column);
        }
      }
      return found;
    });
  }

  @Override
  public Uni<Column> create(WorkspaceId workspace, Change<Column> creation,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Column saved = revised(creation.state());
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Column> save(WorkspaceId workspace, Change<Column> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      saves++;
      interference.run();
      requireUnchanged(workspace, change.state());
      Column saved = revised(change.state());
      put(workspace, saved);
      recorder.commit(workspace, context, Effect.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Column> removal,
      Revision bindings,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      requireUnchanged(workspace, removal.state());
      of(workspace).remove(removal.state().id());
      recorder.commit(workspace, context, Effect.DELETED, null,
          removal.facts());
      return null;
    });
  }

  private void requireUnchanged(WorkspaceId workspace, Column read) {
    Column current = of(workspace).get(read.id());
    if (current == null || !current.revision().equals(read.revision())) {
      throw BoardError.preconditionFailed("A coluna mudou desde a leitura");
    }
  }

  private static Column revised(Column column) {
    return new Column(column.id(), column.board(), column.name(),
        column.position(), column.wip(), column.hidden(), column.locked(),
        column.occupancy(), column.cardsEnd(), column.revision().next());
  }

  private Map<ColumnId, Column> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
