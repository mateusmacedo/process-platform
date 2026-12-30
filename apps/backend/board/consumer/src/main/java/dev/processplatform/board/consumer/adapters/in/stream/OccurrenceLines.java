package dev.processplatform.board.consumer.adapters.in.stream;

import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.OccurrenceOutcome;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.outbox.LogContext;

/**
 * As linhas de resultado das ocorrências que esperavam vaga, uma por
 * ocorrência que saiu da fila, com as chaves de correlação dela no MDC, e não
 * as do fato ou da agenda que a tirou de lá.
 *
 * <p>
 * SAFETY: a linha leva os ids, o vínculo e o desfecho, e nunca o título nem os
 * dados do evento.
 */
final class OccurrenceLines {

  private static final Logger LOG = Logger.getLogger(OccurrenceLines.class);

  private OccurrenceLines() {
  }

  static void handled(List<OccurrenceOutcome> outcomes) {
    for (OccurrenceOutcome outcome : outcomes) {
      LogContext.during(keysOf(outcome), () -> written(outcome));
      outcome.unanswered().ifPresent(failure -> WorkspaceRefusals
          .unanswered(WorkspaceRefusals.CARD, failure));
      if (Handling.WORKSPACE_DELETED.equals(outcome.handling().detail())) {
        WorkspaceRefusals.refused(WorkspaceRefusals.CARD,
            outcome.workspace().value());
      }
    }
  }

  private static void written(OccurrenceOutcome outcome) {
    EventStartRequest request = outcome.waiting().request();
    String occurrence = request.occurrence().id();
    String binding = request.key().value();
    String kind = outcome.handling().kind().name();
    String detail = outcome.handling().detail();
    String since = outcome.waiting().since().toString();
    LOG.infof("Waiting occurrence handled occurrenceId=%s bindingKey=%s"
        + " result=%s detail=%s waitingSince=%s", occurrence, binding, kind,
        detail, since);
  }

  private static Map<String, String> keysOf(OccurrenceOutcome outcome) {
    EventStartRequest request = outcome.waiting().request();
    return Map.of(LogContext.WORKSPACE_ID, outcome.workspace().value(),
        LogContext.OPERATION_ID, outcome.waiting().cause().correlationId(),
        LogContext.RUN_ID, request.run().value(), LogContext.BOARD_ID,
        request.board().value());
  }
}
