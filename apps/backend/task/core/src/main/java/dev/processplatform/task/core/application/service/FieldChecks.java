package dev.processplatform.task.core.application.service;

import dev.processplatform.process.graph.domain.model.DistinctChecks;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.PendingCheck;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import dev.processplatform.task.core.domain.port.out.FieldChecker.Purpose;
import io.smallrye.mutiny.Uni;

/**
 * As conferências de uma tarefa, ao mesmo tempo e com um teto para o conjunto:
 * o que passar do teto fica sem resposta (ADR 0054).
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

  Uni<FieldVerdict> one(TaskTarget target, PersonId person, PendingCheck field,
      Purpose purpose) {
    return checker
        .check(
            new FieldChecker.Request(target.workspace(), target.task(), field,
                person, purpose))
        .ifNoItem().after(limit)
        .recoverWithItem(FieldVerdict.UNAVAILABLE);
  }

  /** Os vereditos da decisão, pelo id do campo. */
  Uni<Map<String, FieldVerdict>> deciding(TaskTarget target, PersonId person,
      List<PendingCheck> fields) {
    if (fields.isEmpty()) {
      return Uni.createFrom().item(Map.of());
    }
    if (fields.stream().anyMatch(PendingCheck::cell)) {
      return batched(target, person, fields);
    }
    List<Uni<FieldVerdict>> calls = fields.stream()
        .map(field -> one(target, person, field, Purpose.DECIDING)).toList();
    return Uni.join().all(calls).andFailFast().map(verdicts -> {
      Map<String, FieldVerdict> byField = new LinkedHashMap<>();
      for (int position = 0; position < fields.size(); position++) {
        byField.put(fields.get(position).fieldId(), verdicts.get(position));
      }
      return byField;
    });
  }

  private Uni<Map<String, FieldVerdict>> batched(TaskTarget target,
      PersonId person, List<PendingCheck> fields) {
    DistinctChecks<PendingCheck> distinct = DistinctChecks.of(fields);
    if (distinct.tooMany()) {
      return Uni.createFrom().failure(TaskError.tooManyCheckedValues(
          "A decisão tem " + distinct.size() + " valores diferentes para"
              + " conferir por API; o máximo é " + MAX_DISTINCT_VALUES + "."));
    }
    return checker
        .checkAll(new FieldChecker.Batch(target.workspace(), target.task(),
            distinct.sent(), fields.size(), person))
        .ifNoItem().after(limit)
        .recoverWithItem(distinct::unanswered)
        .map(distinct::byAddress);
  }
}
