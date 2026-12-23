package dev.processplatform.task.core.application.service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import dev.processplatform.task.core.domain.model.FieldVerdict;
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

  private final FieldChecker checker;
  private final Duration deadline;

  public FieldChecks(FieldChecker checker, Duration deadline) {
    this.checker = Objects.requireNonNull(checker, "checker");
    this.deadline = Objects.requireNonNull(deadline, "deadline");
  }

  Uni<FieldVerdict> one(TaskTarget target, PersonId person, PendingCheck field,
      Purpose purpose) {
    return checker
        .check(
            new FieldChecker.Request(target.workspace(), target.task(), field,
                person, purpose))
        .ifNoItem().after(deadline)
        .recoverWithItem(FieldVerdict.UNAVAILABLE);
  }

  /** Os vereditos da decisão, pelo id do campo. */
  Uni<Map<String, FieldVerdict>> deciding(TaskTarget target, PersonId person,
      List<PendingCheck> fields) {
    if (fields.isEmpty()) {
      return Uni.createFrom().item(Map.of());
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
}
