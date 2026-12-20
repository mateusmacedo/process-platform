package dev.playground.run.persistence;

import dev.playground.process.graph.domain.model.ResumeEntry;
import dev.playground.process.graph.domain.model.RunStepData;
import dev.playground.process.graph.domain.model.StepAssignee;
import dev.playground.run.core.domain.model.MigrationBlock;
import dev.playground.run.core.domain.model.RunMigrationVerdict;
import dev.playground.run.core.domain.model.TaskId;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
      String dueAt, String eventName) {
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
      case RunMigrationVerdict.Migratable migratable -> new VerdictEntry(
          MIGRATABLE, resumeEntry(migratable.entry()), migratable.warnings(),
          migratable.affectedTasks().stream().map(TaskId::value).toList(),
          List.of());
      case RunMigrationVerdict.NotMigratable blocked -> new VerdictEntry(
          NOT_MIGRATABLE, null, List.of(), List.of(),
          blocked.blocks().stream().map(MigrationBlock::code).toList());
    };
  }

  private static ResumeEntryEntry resumeEntry(ResumeEntry entry) {
    Map<String, RunParts.StepDataEntry> data = new HashMap<>();
    entry.data().forEach((step, stepData) -> data.put(step,
        new RunParts.StepDataEntry(stepData.values(), stepData.exit(),
            stepData.note(), stepData.inputs())));
    StepAssignee assignee = entry.assignee();
    return new ResumeEntryEntry(entry.step(), entry.activationId(),
        entry.nextToken(), entry.takenExits(), data, entry.passes(),
        assignee == null ? null : assignee.kind().name(),
        assignee == null ? null : assignee.id(),
        entry.dueAt() == null ? null : entry.dueAt().toString(),
        entry.eventName());
  }

  private static ResumeEntry resumeOf(ResumeEntryEntry entry) {
    Map<String, RunStepData> data = new HashMap<>();
    entry.data().forEach((step, stored) -> data.put(step,
        new RunStepData(stored.values(), stored.exit(), stored.note(),
            stored.inputs())));
    Optional<StepAssignee> assignee = Optional.ofNullable(entry.assigneeKind())
        .map(kind -> new StepAssignee(RunTable.stored(
            StepAssignee.Kind.values(), StepAssignee.Kind::name, kind),
            entry.assigneeId()));
    return new ResumeEntry(entry.step(), entry.activationId(),
        entry.nextToken(), entry.takenExits(), data, entry.passes(),
        assignee.orElse(null),
        entry.dueAt() == null ? null : Instant.parse(entry.dueAt()),
        entry.eventName());
  }
}
