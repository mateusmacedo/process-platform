package dev.processplatform.run.core.application.service;

import dev.processplatform.process.graph.domain.model.DistinctChecks;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.PendingCheck;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;

/**
 * As conferências de um {@code confirm}, num lote só, com um teto para o
 * conjunto: o que passar do teto fica sem resposta (ADR 0054).
 */
public final class FieldChecks {

  public static final Duration DEADLINE = Duration.ofSeconds(8);
  public static final int MAX_DISTINCT_VALUES = DistinctChecks.MAX_VALUES;

  private final FieldChecker checker;
  private final Duration limit;

  public FieldChecks(FieldChecker checker, Duration limit) {
    this.checker = Objects.requireNonNull(checker, "checker");
    this.limit = Objects.requireNonNull(limit, "limit");
  }

  /** Os vereditos, pelo endereço do campo. */
  Uni<Map<String, FieldVerdict>> resolving(RunTarget target, PersonId person,
      List<PendingCheck> pending) {
    if (pending.isEmpty()) {
      return Uni.createFrom().item(Map.of());
    }
    DistinctChecks<PendingCheck> distinct = DistinctChecks.of(pending);
    if (distinct.tooMany()) {
      return Uni.createFrom().failure(RunError.tooManyCheckedValues(
          "A resolução tem " + distinct.size() + " valores diferentes para"
              + " conferir por API; o máximo é " + MAX_DISTINCT_VALUES + "."));
    }
    return checker
        .checkAll(new FieldChecker.Batch(target.workspace(), target.run(),
            distinct.sent(), pending.size(), person))
        .ifNoItem().after(limit)
        .recoverWithItem(distinct::unanswered)
        .map(distinct::byAddress);
  }
}
