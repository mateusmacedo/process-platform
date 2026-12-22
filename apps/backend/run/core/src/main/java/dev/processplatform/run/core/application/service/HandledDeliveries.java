package dev.processplatform.run.core.application.service;

import java.util.List;

import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import io.smallrye.mutiny.Uni;

/**
 * Se a entrega de uma mensagem já deixou um fato causado por ela na linha do
 * tempo da execução, em qualquer página: a mudança que o motor aplicou ou a
 * recusa já gravada.
 *
 * <p>
 * NOTE: a linha do tempo, e não o recibo, que vence em 24 horas, vale também
 * para a entrega que volta da fila de falhas dias depois.
 */
final class HandledDeliveries {

  /** Fatos lidos por página na busca da entrega já aplicada. */
  static final int PAGE = 100;

  private HandledDeliveries() {
  }

  static Uni<Boolean> before(RunTimeline timeline, WorkspaceId workspace,
      RunId run, IdempotencyKey delivery) {
    return page(timeline, workspace, run, delivery.value(), null);
  }

  private static Uni<Boolean> page(RunTimeline timeline,
      WorkspaceId workspace, RunId run, String delivery, String cursor) {
    RunTimeline.Listing listing = new RunTimeline.Listing(run, cursor, PAGE);
    return timeline.list(workspace, listing).flatMap(results -> {
      if (causedBy(results.entries(), delivery)) {
        return Uni.createFrom().item(true);
      }
      if (results.nextCursor() == null) {
        return Uni.createFrom().item(false);
      }
      return page(timeline, workspace, run, delivery, results.nextCursor());
    });
  }

  private static boolean causedBy(List<TimelineEntry> entries,
      String delivery) {
    for (TimelineEntry entry : entries) {
      if (entry.causationId().equals(delivery)) {
        return true;
      }
    }
    return false;
  }
}
