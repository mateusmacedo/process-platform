package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: os registros saem do mais recente (o último
 * guardado) ao mais antigo, e o cursor é a posição da página seguinte.
 */
public class InMemoryRunTimeline implements RunTimeline {

  private final Map<String, List<TimelineEntry>> entries = new LinkedHashMap<>();

  public void append(WorkspaceId workspace, RunId run, TimelineEntry entry) {
    entries.computeIfAbsent(keyOf(workspace, run), key -> new ArrayList<>())
        .add(0, entry);
  }

  public void clear() {
    entries.clear();
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<TimelineEntry> all = entries
          .getOrDefault(keyOf(workspace, listing.run()), List.of());
      int from = start(listing.cursor(), all.size());
      int to = Math.min(from + listing.limit(), all.size());
      String next = to < all.size() ? Integer.toString(to) : null;
      return new Results(all.subList(from, to), next);
    });
  }

  private static int start(String cursor, int size) {
    if (cursor == null) {
      return 0;
    }
    if (!cursor.matches("\\d{1,9}") || Integer.parseInt(cursor) > size) {
      throw RunError.invalidInput("O cursor da página é inválido.");
    }
    return Integer.parseInt(cursor);
  }

  private static String keyOf(WorkspaceId workspace, RunId run) {
    return workspace.value() + "/" + run.value();
  }
}
