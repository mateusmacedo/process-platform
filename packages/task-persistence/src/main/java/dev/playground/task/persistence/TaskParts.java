package dev.playground.task.persistence;

import dev.playground.task.core.domain.model.Decided;
import dev.playground.task.core.domain.model.TaskDecision;
import dev.playground.task.core.domain.model.TaskForm;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * As partes aninhadas da tarefa, gravadas como texto JSON no item dela: o
 * formulário da etapa e a decisão, com os valores pelo id do campo. Os
 * opcionais vazios ficam nulos no JSON; o valor nulo da decisão fica no mapa,
 * porque é um valor recusado pelo campo.
 */
final class TaskParts {

  record OptionEntry(String id, String name) {
  }

  /**
   * NOTE: {@code interrupting} nulo é de uma tarefa gravada antes da marca, e
   * a exceção dela conta como interruptiva.
   */
  record ExceptionEntry(String id, String name, Boolean interrupting) {
  }

  record FieldEntry(String id, String label, String type, boolean required,
      List<String> options) {
  }

  /**
   * NOTE: {@code initialValues} nulo é de uma tarefa gravada antes dos valores
   * iniciais, e o formulário dela começa vazio.
   */
  record FormEntry(String kind, String resolution, List<OptionEntry> choices,
      List<ExceptionEntry> exceptions, List<FieldEntry> fields,
      Map<String, Object> initialValues) {
  }

  record DecidedEntry(String action, List<String> exits,
      Map<String, Object> values, String note, String exception, String by,
      String at) {
  }

  private TaskParts() {
  }

  static String form(TaskForm form) {
    List<FieldEntry> fields = new ArrayList<>();
    for (TaskForm.FormField field : form.fields()) {
      fields.add(new FieldEntry(field.id(), field.label(),
          field.type().value(), field.required(), field.options()));
    }
    return JsonText.write(new FormEntry(form.kind().value(),
        form.resolution().value(), optionEntries(form.choices()),
        exceptionEntries(form.exceptions()), fields, form.initialValues()));
  }

  static TaskForm form(String json) {
    FormEntry entry = JsonText.read(json, FormEntry.class);
    List<TaskForm.FormField> fields = new ArrayList<>();
    for (FieldEntry field : entry.fields()) {
      TaskForm.FieldType type = TaskTable.stored(TaskForm.FieldType.values(),
          TaskForm.FieldType::value, field.type());
      fields.add(new TaskForm.FormField(field.id(), field.label(), type,
          field.required(), field.options()));
    }
    TaskForm.StepKind kind = TaskTable.stored(TaskForm.StepKind.values(),
        TaskForm.StepKind::value, entry.kind());
    TaskForm.Resolution resolution = TaskTable.stored(
        TaskForm.Resolution.values(), TaskForm.Resolution::value,
        entry.resolution());
    Map<String, Object> initials = entry.initialValues() == null
        ? Map.of()
        : entry.initialValues();
    return new TaskForm(kind, resolution, options(entry.choices()),
        exceptions(entry.exceptions()), fields, initials);
  }

  static String decided(Decided decided) {
    TaskDecision decision = decided.decision();
    return JsonText.write(new DecidedEntry(decision.action().value(),
        decision.exits(), decision.values(), decision.note().orElse(null),
        decision.exception().orElse(null), decided.by().value(),
        decided.at().toString()));
  }

  static Decided decided(String json) {
    DecidedEntry entry = JsonText.read(json, DecidedEntry.class);
    TaskDecision.Action action = TaskTable.stored(
        TaskDecision.Action.values(), TaskDecision.Action::value,
        entry.action());
    TaskDecision decision = new TaskDecision(action, entry.exits(),
        new LinkedHashMap<>(entry.values()),
        Optional.ofNullable(entry.note()),
        Optional.ofNullable(entry.exception()));
    return new Decided(decision, TaskTable.actor(entry.by()),
        Instant.parse(entry.at()));
  }

  private static List<OptionEntry> optionEntries(
      List<TaskForm.Option> options) {
    List<OptionEntry> entries = new ArrayList<>();
    for (TaskForm.Option option : options) {
      entries.add(new OptionEntry(option.id(), option.name()));
    }
    return entries;
  }

  private static List<ExceptionEntry> exceptionEntries(
      List<TaskForm.ExceptionOption> exceptions) {
    List<ExceptionEntry> entries = new ArrayList<>();
    for (TaskForm.ExceptionOption exception : exceptions) {
      entries.add(new ExceptionEntry(exception.id(), exception.name(),
          exception.interrupting()));
    }
    return entries;
  }

  private static List<TaskForm.ExceptionOption> exceptions(
      List<ExceptionEntry> entries) {
    List<TaskForm.ExceptionOption> exceptions = new ArrayList<>();
    for (ExceptionEntry entry : entries) {
      boolean interrupting = !Boolean.FALSE.equals(entry.interrupting());
      exceptions.add(new TaskForm.ExceptionOption(entry.id(), entry.name(),
          interrupting));
    }
    return exceptions;
  }

  private static List<TaskForm.Option> options(List<OptionEntry> entries) {
    List<TaskForm.Option> options = new ArrayList<>();
    for (OptionEntry entry : entries) {
      options.add(new TaskForm.Option(entry.id(), entry.name()));
    }
    return options;
  }
}
