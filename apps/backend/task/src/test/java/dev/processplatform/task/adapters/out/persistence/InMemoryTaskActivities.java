package dev.processplatform.task.adapters.out.persistence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.TaskActivities;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Segue o contrato da porta (do registro mais recente ao mais antigo, o mesmo
 * instante pelo {@code eventId}, do maior ao menor); a leitura de verdade é
 * testada no adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryTaskActivities implements TaskActivities {

  private static final Comparator<TaskActivity> MOST_RECENT_FIRST = Comparator
      .comparing(TaskActivity::occurredAt)
      .thenComparing(TaskActivity::eventId).reversed();

  private final Map<String, List<TaskActivity>> stored = new ConcurrentHashMap<>();

  public void clear() {
    stored.clear();
  }

  public void add(WorkspaceId workspace, TaskId task, TaskActivity activity) {
    stored.computeIfAbsent(key(workspace, task),
        unused -> new CopyOnWriteArrayList<>()).add(activity);
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<TaskActivity> ordered = new ArrayList<>(
          stored.getOrDefault(key(workspace, listing.task()), List.of()));
      ordered.sort(MOST_RECENT_FIRST);
      int start = listing.cursor() == null
          ? 0
          : positionAfter(ordered, listing.cursor());
      int end = Math.min(start + listing.limit(), ordered.size());
      String next = end < ordered.size()
          ? ordered.get(end - 1).eventId()
          : null;
      return new Results(ordered.subList(start, end), next);
    });
  }

  private static int positionAfter(List<TaskActivity> ordered,
      String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).eventId().equals(cursor)) {
        return index + 1;
      }
    }
    throw TaskError.invalidInput("Cursor do histórico da tarefa inválido");
  }

  private static String key(WorkspaceId workspace, TaskId task) {
    return workspace.value() + "/" + task.value();
  }
}
