package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.MigrationBlock;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.persistence.BoundaryEntries.CycleEntry;

/**
 * NOTE: a entrada de retomada e o veredito como JSON, no item que os guarda.
 * Os tipos de dado da etapa seguem a forma de {@link RunParts}, e o veredito
 * recusado guarda só os códigos estáveis dos motivos.
 */
final class MigrationVerdicts {

  private static final String MIGRATABLE = "migratable";
  private static final String NOT_MIGRATABLE = "not_migratable";

  private MigrationVerdicts() {
  }

  record ResumeEntryEntry(String step, String activationId, int nextToken,
      List<String> takenExits, Map<String, RunParts.StepDataEntry> data,
      Map<String, Integer> passes, String assigneeKind, String assigneeId,
      String dueAt, String eventName,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<CorrelationEntries.KeyValueEntry> keys,
      List<TaskCandidateBodies.CandidateEntry> candidates,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<BoundaryDueEntry> boundaryDues) {
  }

  /**
   * NOTE: sem {@code dueAt}, a borda já disparou e não arma de novo;
   * {@code cycle} só existe na que está no meio de um ciclo.
   */
  record BoundaryDueEntry(String boundary,
      @JsonInclude(JsonInclude.Include.NON_NULL) String dueAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) CycleEntry cycle) {
  }

  record VerdictEntry(String kind, ResumeEntryEntry resume,
      List<String> warnings, List<String> affectedTasks, List<String> blocks) {
  }

  static String resume(ResumeEntry entry) {
    return JsonText.write(resumeEntry(entry));
  }

  static ResumeEntry resumeOf(String json) {
    return resumeOf(JsonText.read(json, ResumeEntryEntry.class));
  }

  static String verdict(RunMigrationVerdict verdict) {
    return JsonText.write(verdictEntry(verdict));
  }

  static RunMigrationVerdict verdictOf(String json) {
    VerdictEntry entry = JsonText.read(json, VerdictEntry.class);
    if (MIGRATABLE.equals(entry.kind())) {
      return new RunMigrationVerdict.Migratable(resumeOf(entry.resume()),
          entry.warnings(), entry.affectedTasks().stream()
              .map(TaskId::new).toList());
    }
    return new RunMigrationVerdict.NotMigratable(entry.blocks().stream()
        .map(code -> RunTable.stored(MigrationBlock.values(),
            MigrationBlock::code, code))
        .toList());
  }

  private static VerdictEntry verdictEntry(RunMigrationVerdict verdict) {
    return switch (verdict) {
      case RunMigrationVerdict.Migratable(var entry, var warnings, var affectedTasks) ->
        new VerdictEntry(MIGRATABLE,
            resumeEntry(entry), warnings,
            affectedTasks.stream().map(TaskId::value).toList(), List.of());
      case RunMigrationVerdict.NotMigratable(var blocks) -> new VerdictEntry(
          NOT_MIGRATABLE, null, List.of(), List.of(),
          blocks.stream().map(MigrationBlock::code).toList());
    };
  }

  private static ResumeEntryEntry resumeEntry(ResumeEntry entry) {
    Map<String, RunParts.StepDataEntry> data = new HashMap<>();
    entry.data().forEach((step, stepData) -> data.put(step,
        new RunParts.StepDataEntry(stepData.values(), stepData.exit(),
            stepData.note(), stepData.inputs(),
            entry.uncheckedFields().getOrDefault(step, List.of()))));
    StepAssignee assignee = entry.assignee();
    return new ResumeEntryEntry(entry.step(), entry.activationId(),
        entry.nextToken(), entry.takenExits(), data, entry.passes(),
        assignee == null ? null : assignee.kind().name(),
        assignee == null ? null : assignee.id(),
        entry.dueAt() == null ? null : entry.dueAt().toString(),
        entry.eventName(), CorrelationEntries.entriesOf(entry.keys()),
        entry.candidates() == null
            ? null
            : TaskCandidateBodies.stored(entry.candidates()),
        boundaryDues(entry.boundaryDues()));
  }

  private static ResumeEntry resumeOf(ResumeEntryEntry entry) {
    Map<String, RunStepData> data = new HashMap<>();
    Map<String, List<String>> uncheckedFields = new HashMap<>();
    entry.data().forEach((step, stored) -> {
      data.put(step, new RunStepData(stored.values(), stored.exit(),
          stored.note(), stored.inputs()));
      if (stored.uncheckedFields() != null
          && !stored.uncheckedFields().isEmpty()) {
        uncheckedFields.put(step, stored.uncheckedFields());
      }
    });
    Optional<StepAssignee> assignee = Optional.ofNullable(entry.assigneeKind())
        .map(kind -> new StepAssignee(RunTable.stored(
            StepAssignee.Kind.values(), StepAssignee.Kind::name, kind),
            entry.assigneeId()));
    return new ResumeEntry(entry.step(), entry.activationId(),
        entry.nextToken(), entry.takenExits(), data, entry.passes(),
        assignee.orElse(null),
        entry.dueAt() == null ? null : Instant.parse(entry.dueAt()),
        entry.eventName(), uncheckedFields,
        CorrelationEntries.keyValuesOf(entry.keys()),
        entry.candidates() == null
            ? null
            : TaskCandidateBodies.read(entry.candidates()),
        boundaryDuesOf(entry.boundaryDues()));
  }

  private static List<BoundaryDueEntry> boundaryDues(
      List<ResumeEntry.BoundaryDue> dues) {
    return dues.stream()
        .map(due -> new BoundaryDueEntry(due.exception(),
            due.dueAt() == null ? null : due.dueAt().toString(),
            cycleEntry(due)))
        .toList();
  }

  private static CycleEntry cycleEntry(ResumeEntry.BoundaryDue due) {
    return Optional.ofNullable(due.cycle())
        .flatMap(timer -> BoundaryCycle.of(timer, due.dueAt()))
        .map(CycleEntry::of).orElse(null);
  }

  /** NOTE: sem {@code entries}, o item é anterior aos relógios das bordas. */
  private static List<ResumeEntry.BoundaryDue> boundaryDuesOf(
      List<BoundaryDueEntry> entries) {
    return entries == null
        ? List.of()
        : entries.stream().map(MigrationVerdicts::boundaryDueOf).toList();
  }

  private static ResumeEntry.BoundaryDue boundaryDueOf(BoundaryDueEntry entry) {
    Instant dueAt = entry.dueAt() == null ? null : Instant.parse(entry.dueAt());
    RunTimer cycle = entry.cycle() == null
        ? null
        : entry.cycle().cycle().timer();
    return new ResumeEntry.BoundaryDue(entry.boundary(), dueAt, cycle);
  }
}
