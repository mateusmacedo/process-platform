package dev.processplatform.board.adapters.out.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.processplatform.board.core.domain.model.ChangeScope;
import dev.processplatform.board.core.domain.model.ResourceChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Changes;
import dev.processplatform.board.persistence.DynamoBoardChanges;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ChangeLogReader;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O adaptador de verdade, com as regras do registro (o cursor, a página, a
 * margem e a retenção), sobre um registro em memória que segue o contrato da
 * leitura do índice (depois da posição, antes de {@code until}, na ordem do
 * instante e do {@code eventId}, até o limite); a leitura de verdade é
 * testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryChanges implements Changes {

  private static final Comparator<ChangeLog.Position> LOG_ORDER = Comparator
      .comparing(ChangeLog.Position::at)
      .thenComparing(ChangeLog.Position::eventId);

  private final Map<String, List<ChangeLogReader.Change>> stored = new ConcurrentHashMap<>();
  private final Changes adapter = new DynamoBoardChanges(this::read,
      Clock.systemUTC());

  public void clear() {
    stored.clear();
  }

  public void add(WorkspaceId workspace, String eventId,
      ResourceChange change) {
    ChangeScope scope = change.scope();
    stored.computeIfAbsent(workspace.value(),
        unused -> new CopyOnWriteArrayList<>())
        .add(new ChangeLogReader.Change(
            new ChangeLog.Position(change.occurredAt(), eventId),
            change.resourceType(), change.resourceId(), change.revision(),
            new ChangeLog.Scope(scope.boardId(), scope.cardId(),
                scope.runId(), scope.taskId()),
            change.type(), change.occurredAt()));
  }

  @Override
  public Uni<Page> after(WorkspaceId workspace, Optional<String> after) {
    return adapter.after(workspace, after);
  }

  private Uni<ChangeLogReader.Page> read(String workspaceId,
      ChangeLog.Position after, Instant until, int limit) {
    return Uni.createFrom().item(() -> {
      List<ChangeLogReader.Change> eligible = new ArrayList<>();
      for (ChangeLogReader.Change entry : stored.getOrDefault(workspaceId,
          List.of())) {
        boolean afterTheCursor = LOG_ORDER.compare(entry.position(),
            after) > 0;
        if (afterTheCursor && entry.position().at().isBefore(until)) {
          eligible.add(entry);
        }
      }
      eligible.sort(
          Comparator.comparing(ChangeLogReader.Change::position, LOG_ORDER));
      List<ChangeLogReader.Change> page = eligible.subList(0,
          Math.min(limit, eligible.size()));
      Optional<ChangeLog.Position> last = page.isEmpty()
          ? Optional.empty()
          : Optional.of(page.get(page.size() - 1).position());
      return new ChangeLogReader.Page(page, last, eligible.size() > limit);
    });
  }
}
