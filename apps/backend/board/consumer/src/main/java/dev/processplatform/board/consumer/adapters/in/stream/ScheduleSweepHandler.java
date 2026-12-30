package dev.processplatform.board.consumer.adapters.in.stream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Outcome;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.ScheduleRun;
import dev.processplatform.board.core.application.service.RunScheduledAutomations;
import dev.processplatform.outbox.MessageSpan;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code schedule-sweep} (ADR 0047), acionada pela agenda do
 * {@code serverless.yml} a cada minuto: dispara as agendas vencidas do quadro
 * e responde o resumo. O evento da agenda não traz nada que ela use.
 *
 * <p>
 * WHY: a falha de leitura para a varredura e fica no log, uma vez; a seguinte,
 * um minuto depois, tenta de novo, então a invocação não falha para a Lambda
 * repetir, como o {@code reconciler}.
 */
@Named(FunctionSpans.SCHEDULE_SWEEP)
public class ScheduleSweepHandler implements RequestStreamHandler {

  /** Agendas vencidas por varredura; cada uma lê até 50 cartões. */
  static final int SCHEDULES_PER_RUN = 10;
  static final Duration RUN_TIMEOUT = Duration.ofSeconds(50);
  private static final Logger LOG = Logger
      .getLogger(ScheduleSweepHandler.class);

  private final ObjectMapper json;
  private final RunScheduledAutomations sweep;

  @Inject
  public ScheduleSweepHandler(ObjectMapper json,
      RunScheduledAutomations sweep) {
    this.json = Objects.requireNonNull(json, "json");
    this.sweep = Objects.requireNonNull(sweep, "sweep");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    ObjectNode response = json.createObjectNode();
    try (
        MessageSpan span = FunctionSpans.open(FunctionSpans.SCHEDULE_SWEEP)) {
      swept(response, span);
    }
    json.writeValue(output, response);
  }

  private void swept(ObjectNode response, MessageSpan span) {
    try {
      List<ScheduleRun> runs = sweep.execute(SCHEDULES_PER_RUN).await()
          .atMost(RUN_TIMEOUT).runs();
      logged(runs);
      response.put("found", runs.size())
          .put("ran", count(runs, Outcome.RAN))
          .put("lostRace", count(runs, Outcome.LOST_RACE))
          .put("disabled", count(runs, Outcome.DISABLED))
          .put("boardMissing", count(runs, Outcome.BOARD_MISSING))
          .put("failed", count(runs, Outcome.FAILED))
          .put("workspaceDeleted", count(runs, Outcome.WORKSPACE_DELETED))
          .put("truncated", truncated(runs))
          .put("stopped", false);
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Scheduled automation sweep stopped; the next run"
          + " retries the schedules still due");
      response.put("stopped", true);
    }
  }

  private static long count(List<ScheduleRun> runs, Outcome outcome) {
    return runs.stream().filter(run -> run.outcome() == outcome).count();
  }

  private static long truncated(List<ScheduleRun> runs) {
    return runs.stream().filter(ScheduleRun::truncated).count();
  }

  private static void logged(List<ScheduleRun> runs) {
    for (ScheduleRun run : runs) {
      if (run.outcome() == Outcome.FAILED) {
        LOG.warnf("Scheduled automation %s failed: %s",
            run.automation().value(),
            run.failure().orElse("sem detalhe"));
      }
      run.closed().ifPresent(workspace -> WorkspaceRefusals
          .refused(WorkspaceRefusals.SCHEDULE, workspace.value()));
      run.unanswered().ifPresent(failure -> WorkspaceRefusals
          .unanswered(WorkspaceRefusals.SCHEDULE, failure));
      if (run.truncated()) {
        LOG.warnf(
            "Scheduled automation %s read the first %d cards of its column;"
                + " the rest waits for the next run",
            run.automation().value(),
            RunScheduledAutomations.CARDS_PER_RUN);
      }
    }
    LOG.infof("Scheduled automations swept found=%d", runs.size());
  }
}
