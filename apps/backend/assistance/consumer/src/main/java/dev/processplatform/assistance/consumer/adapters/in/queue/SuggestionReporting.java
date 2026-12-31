package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.logging.Logger;

import dev.processplatform.assistance.core.domain.model.LoopSummary;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.outbox.MetricLines;

/**
 * A linha e as medidas de uma sugestão respondida. Nada do que a pessoa
 * escreveu nem do que o modelo propôs passa por aqui.
 */
@ApplicationScoped
public class SuggestionReporting {

  private static final Logger LOG = Logger
      .getLogger(SuggestionReporting.class);
  private static final String STAGE_MILLIS = "SuggestionStageMillis";
  private static final String TOOL_CALLS = "ToolCalls";
  private static final String RETRIES = "SuggestionRetries";
  private static final String REFUSALS = "SuggestionRefusals";
  private static final String OVERRUN = "SpendOverrun";
  private static final String STAGE = "Stage";
  private static final String REASON = "Reason";

  private final MetricLines metrics = MetricLines.ofThisApplication();

  void queuedFor(Duration waited) {
    metrics.milliseconds(STAGE_MILLIS, waited, Map.of(STAGE, "queue"));
  }

  void report(SuggestionReport report) {
    line(report);
    metrics.milliseconds(STAGE_MILLIS, report.elapsed(),
        Map.of(STAGE, "answer"));
    for (CallRecord call : report.loop().calls()) {
      metrics.count(TOOL_CALLS, 1,
          Map.of("Tool", call.tool(), "Outcome", call.outcome()));
    }
    for (SuggestionFailure reason : report.retriedAfter()) {
      metrics.count(RETRIES, 1, Map.of(REASON, reason.value()));
    }
    if (isRefusal(report.outcome())) {
      metrics.count(REFUSALS, 1, Map.of(REASON, report.outcome()));
    }
    if (report.overrunMicros() > 0) {
      metrics.count(OVERRUN, 1,
          Map.of("overrunMicros", String.valueOf(report.overrunMicros())));
    }
  }

  private static boolean isRefusal(String outcome) {
    return SuggestionFailure.PERMISSION_REVOKED.value().equals(outcome)
        || SuggestionFailure.WORKSPACE_DELETED.value().equals(outcome);
  }

  private static void line(SuggestionReport report) {
    LoopSummary loop = report.loop();
    String retried = report.retriedAfter().stream()
        .map(SuggestionFailure::value).collect(Collectors.joining(","));
    LOG.infof(
        "Suggestion answered suggestionId=%s workspaceId=%s intent=%s"
            + " draftRevision=%d outcome=%s provider=%s model=%s"
            + " inputTokens=%d outputTokens=%d cacheReadTokens=%d"
            + " cacheWriteTokens=%d costMicros=%d attempts=%d"
            + " retriedAfter=%s elapsedMs=%d bypassedApprovals=%d"
            + " changedSteps=%d unguaranteedData=%d turns=%d reads=%d parts=%d stopped=%s"
            + " partial=%b overrunMicros=%d loopEnd=%s stage=%s stageTool=%s",
        report.id().value(), report.workspace().value(),
        report.intent().value(), report.draftRevision(), report.outcome(),
        report.provider() == null ? "" : report.provider().value(),
        report.usage().modelVersion(), report.usage().inputTokens(),
        report.usage().outputTokens(), report.usage().cacheReadTokens(),
        report.usage().cacheWriteTokens(), report.usage().costMicros(),
        report.attempts(), retried, report.elapsed().toMillis(),
        report.bypassedApprovals(), report.changedSteps(),
        report.unguaranteedData(), loop.turns(),
        loop.reads(), loop.parts(), loop.gateReason(), loop.partial(),
        report.overrunMicros(), loop.end() == null ? "" : loop.end(),
        report.stage().value(), report.tool() == null ? "" : report.tool());
  }
}
