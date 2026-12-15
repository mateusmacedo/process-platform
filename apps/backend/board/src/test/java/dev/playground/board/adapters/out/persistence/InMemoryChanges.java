package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.ChangeCursor;
import dev.playground.board.core.domain.model.ResourceChange;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Changes;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Segue o contrato da porta (depois do cursor, antes de {@code until}, na
 * ordem do instante e do {@code eventId}, até o limite); a leitura de verdade
 * é testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryChanges implements Changes {

  private static final Comparator<ChangeCursor> LOG_ORDER = Comparator
      .comparing(ChangeCursor::at).thenComparing(ChangeCursor::eventId);

  private record Stored(ChangeCursor position, ResourceChange change) {
  }

  private final Map<WorkspaceId, List<Stored>> stored = new ConcurrentHashMap<>();

  public void clear() {
    stored.clear();
  }

  public void add(WorkspaceId workspace, String eventId,
      ResourceChange change) {
    stored.computeIfAbsent(workspace, unused -> new CopyOnWriteArrayList<>())
        .add(new Stored(new ChangeCursor(change.occurredAt(), eventId),
            change));
  }

  @Override
  public Uni<Page> after(WorkspaceId workspace, ChangeCursor after,
      Instant until, int limit) {
    return Uni.createFrom().item(() -> {
      List<Stored> eligible = new ArrayList<>();
      for (Stored entry : stored.getOrDefault(workspace, List.of())) {
        boolean afterTheCursor = LOG_ORDER.compare(entry.position(),
            after) > 0;
        if (afterTheCursor && entry.position().at().isBefore(until)) {
          eligible.add(entry);
        }
      }
      eligible.sort(Comparator.comparing(Stored::position, LOG_ORDER));
      List<Stored> page = eligible.subList(0,
          Math.min(limit, eligible.size()));
      Optional<ChangeCursor> last = page.isEmpty()
          ? Optional.empty()
          : Optional.of(page.get(page.size() - 1).position());
      return new Page(page.stream().map(Stored::change).toList(), last,
          eligible.size() > limit);
    });
  }
}
