package dev.playground.board.adapters.out.persistence;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Columns;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (revisão conferida e ocupação zero ao remover); a
 * gravação de verdade é testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryColumns implements Columns {

  private final Map<String, Column> stored = new ConcurrentHashMap<>();
  private final InMemoryReceipts receipts;

  InMemoryColumns(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  public void clear() {
    stored.clear();
  }

  public void put(WorkspaceId workspace, Column column) {
    stored.put(key(workspace, column), column);
  }

  public Column get(WorkspaceId workspace, Column column) {
    return stored.get(key(workspace, column));
  }

  @Override
  public Uni<List<Column>> of(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> {
      String prefix = workspace.value() + "/" + board.value() + "/";
      List<Column> found = new ArrayList<>();
      for (Map.Entry<String, Column> entry : stored.entrySet()) {
        if (entry.getKey().startsWith(prefix)) {
          found.add(entry.getValue());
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
      receipts.record(workspace, context, Outcome.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Column> save(WorkspaceId workspace, Change<Column> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      requireUnchanged(workspace, change.state());
      Column saved = revised(change.state());
      put(workspace, saved);
      receipts.record(workspace, context, Outcome.CHANGED, saved,
          change.facts());
      return saved;
    });
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Column> removal,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      requireUnchanged(workspace, removal.state());
      stored.remove(key(workspace, removal.state()));
      receipts.record(workspace, context, Outcome.DELETED, null,
          removal.facts());
      return null;
    });
  }

  private void requireUnchanged(WorkspaceId workspace, Column read) {
    Column current = stored.get(key(workspace, read));
    if (current == null || !current.revision().equals(read.revision())) {
      throw BoardError.preconditionFailed("A coluna mudou desde a leitura");
    }
  }

  private static Column revised(Column column) {
    return new Column(column.id(), column.board(), column.name(),
        column.position(), column.wip(), column.hidden(), column.locked(),
        column.occupancy(), column.cardsEnd(), column.revision().next());
  }

  private static String key(WorkspaceId workspace, Column column) {
    return workspace.value() + "/" + column.board().value() + "/"
        + column.id().value();
  }
}
