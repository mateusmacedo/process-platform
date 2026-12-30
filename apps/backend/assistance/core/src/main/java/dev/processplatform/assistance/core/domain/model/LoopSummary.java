package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.TurnStatus;

/**
 * O que os laços de uma sugestão fizeram, somados, sem texto de ninguém.
 *
 * <p>
 * NOTE: {@code end} e {@code status} são do último laço e são nulos quando
 * nenhum rodou; {@code status} só vale com o fim {@code PROVIDER}.
 */
public record LoopSummary(LoopEnd end, TurnStatus status, String gateReason,
    int turns, int reads, int parts, List<CallRecord> calls,
    Duration retryAfter, boolean partial) {

  public static final LoopSummary NONE = new LoopSummary(null, null, "", 0, 0,
      0, List.of(), Duration.ZERO, false);

  public LoopSummary {
    Objects.requireNonNull(gateReason, "gateReason");
    Objects.requireNonNull(retryAfter, "retryAfter");
    calls = List.copyOf(calls);
  }

  /** Soma mais um laço aos anteriores. */
  public LoopSummary plus(LoopReport report) {
    List<CallRecord> all = new ArrayList<>(calls);
    all.addAll(report.calls());
    return new LoopSummary(report.end(),
        report.end() == LoopEnd.PROVIDER ? report.lastStatus() : null,
        report.gateReason(), turns + report.turns(), reads + report.reads(),
        parts + report.parts(), all, report.retryAfter(), partial);
  }

  /** Se a proposta gravada é o que chegou antes de a pessoa parar. */
  public LoopSummary markedPartial(boolean stopped) {
    return new LoopSummary(end, status, gateReason, turns, reads, parts, calls,
        retryAfter, stopped);
  }
}
