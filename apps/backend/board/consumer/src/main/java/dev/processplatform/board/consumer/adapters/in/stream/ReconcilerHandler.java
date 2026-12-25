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

import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.outbox.MessageSpan;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code reconciler} (ADR 0042), acionada pela agenda do
 * {@code serverless.yml} a cada minuto: admite as esperas por vaga cujo aviso
 * se perdeu no stream e vence as de prazo passado, e responde o resumo. O
 * evento da agenda não traz nada que ela use.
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

  @Inject
  public ReconcilerHandler(ObjectMapper json,
      ReconcileCapacityWaits reconcile) {
    this.json = Objects.requireNonNull(json, "json");
    this.reconcile = Objects.requireNonNull(reconcile, "reconcile");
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
    try {
      ReconcileCapacityWaits.Report report = reconcile.execute().await()
          .atMost(RUN_TIMEOUT);
      logged(report);
      response.put("found", report.found())
          .put("admitted", report.admitted())
          .put("settled", report.settled()).put("expired", report.expired())
          .put("failed", report.failed()).put("deferred", report.deferred())
          .put("stopped", false);
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Capacity wait reconciliation stopped; the next run"
          + " retries the waits still queued");
      response.put("stopped", true);
    }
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
