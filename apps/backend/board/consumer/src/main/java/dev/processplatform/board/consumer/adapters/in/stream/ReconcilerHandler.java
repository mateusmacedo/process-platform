package dev.processplatform.board.consumer.adapters.in.stream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.Objects;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.board.core.application.service.ReconcileWaitingOccurrences;
import dev.processplatform.outbox.MessageSpan;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code reconciler} (ADR 0042), acionada pela agenda do
 * {@code serverless.yml} a cada minuto: admite as esperas por vaga cujo aviso
 * se perdeu no stream e vence as de prazo passado, cria os cartões das
 * ocorrências que esperavam a vaga e responde o resumo. O evento da agenda não
 * traz nada que ela use.
 *
 * <p>
 * WHY: a falha (da tabela) para a execução e fica no log, uma vez; a
 * seguinte, um minuto depois, tenta de novo, então a invocação não falha
 * para a Lambda repetir, como a {@code sweep} da outbox.
 */
@Named(FunctionSpans.RECONCILER)
public class ReconcilerHandler implements RequestStreamHandler {

  static final Duration RUN_TIMEOUT = Duration.ofSeconds(50);
  private static final Logger LOG = Logger.getLogger(ReconcilerHandler.class);

  private final ObjectMapper json;
  private final ReconcileCapacityWaits reconcile;
  private final ReconcileWaitingOccurrences reconcileOccurrences;

  @Inject
  public ReconcilerHandler(ObjectMapper json,
      ReconcileCapacityWaits reconcile,
      ReconcileWaitingOccurrences reconcileOccurrences) {
    this.json = Objects.requireNonNull(json, "json");
    this.reconcile = Objects.requireNonNull(reconcile, "reconcile");
    this.reconcileOccurrences = Objects.requireNonNull(reconcileOccurrences,
        "reconcileOccurrences");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    ObjectNode response = json.createObjectNode();
    try (MessageSpan span = FunctionSpans.open(FunctionSpans.RECONCILER)) {
      reconciled(response, span);
    }
    json.writeValue(output, response);
  }

  private void reconciled(ObjectNode response, MessageSpan span) {
    long startedAt = System.nanoTime();
    try {
      ReconcileCapacityWaits.Report report = reconcile.execute().await()
          .atMost(RUN_TIMEOUT);
      logged(report);
      report.closed().forEach(workspace -> WorkspaceRefusals
          .refused(WorkspaceRefusals.CAPACITY, workspace.value()));
      report.unanswered().forEach(failure -> WorkspaceRefusals
          .unanswered(WorkspaceRefusals.CAPACITY, failure));
      response.put("found", report.found())
          .put("admitted", report.admitted())
          .put("settled", report.settled()).put("expired", report.expired())
          .put("failed", report.failed()).put("deferred", report.deferred());
      ReconcileWaitingOccurrences.Report occurrences = reconcileOccurrences
          .execute().await().atMost(left(startedAt));
      OccurrenceLines.handled(occurrences.outcomes());
      summarized(occurrences, response.putObject("occurrences"));
      response.put("stopped", false);
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Capacity wait reconciliation stopped; the next run"
          + " retries the waits still queued");
      response.put("stopped", true);
    }
  }

  /** WHY: as duas filas dividem o prazo, que cabe no da função. */
  private static Duration left(long startedAt) {
    Duration left = RUN_TIMEOUT.minusNanos(System.nanoTime() - startedAt);
    return left.isPositive() ? left : Duration.ofMillis(1);
  }

  private static void summarized(ReconcileWaitingOccurrences.Report report,
      ObjectNode summary) {
    long created = counted(report, Handling.Kind.APPLIED);
    long refused = counted(report, Handling.Kind.REFUSED);
    long dropped = counted(report, Handling.Kind.IGNORED);
    summary.put("found", report.found()).put("created", created)
        .put("refused", refused).put("dropped", dropped)
        .put("failed", report.failed()).put("deferred", report.deferred());
    Logger.Level level = report.failed() + report.deferred() > 0
        ? Logger.Level.WARN
        : Logger.Level.INFO;
    LOG.logf(level, "Waiting occurrences reconciled found=%d created=%d"
        + " refused=%d dropped=%d failed=%d deferred=%d", report.found(),
        created, refused, dropped, report.failed(), report.deferred());
  }

  private static long counted(ReconcileWaitingOccurrences.Report report,
      Handling.Kind kind) {
    return report.outcomes().stream()
        .filter(outcome -> outcome.handling().kind() == kind).count();
  }

  private static void logged(ReconcileCapacityWaits.Report report) {
    if (report.deferred() > 0) {
      LOG.warnf("Capacity wait reconciliation hit its limit; the next run"
          + " goes on found=%d admitted=%d settled=%d expired=%d failed=%d"
          + " deferred=%d", report.found(), report.admitted(),
          report.settled(), report.expired(), report.failed(),
          report.deferred());
      return;
    }
    LOG.infof("Capacity waits reconciled found=%d admitted=%d settled=%d"
        + " expired=%d failed=%d", report.found(), report.admitted(),
        report.settled(), report.expired(), report.failed());
  }
}
