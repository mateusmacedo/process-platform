package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * O formulário da tarefa em texto JSON, com as escolhas, as bordas, os campos e
 * o item de um "para cada". O incidente guarda o formulário inteiro; a ativação
 * e as escutas usam só o item e a borda.
 */
final class FormEntries {

  record FormEntry(String kind, String resolution, List<OptionEntry> choices,
      List<ExceptionEntry> exceptions, List<FieldEntry> fields,
      Map<String, Object> initialValues,
      @JsonInclude(JsonInclude.Include.NON_NULL) ItemEntry item,
      @JsonInclude(JsonInclude.Include.NON_NULL) String description,
      @JsonInclude(JsonInclude.Include.NON_NULL) RepetitionEntry repetition) {
  }

  record OptionEntry(String id, String name) {
  }

  record ExceptionEntry(String id, String name, boolean interrupting) {
  }

  /**
   * NOTE: {@code key} e {@code visibleWhen} só existem no formulário em que
   * algum campo tem regra de exibição (ADR 0019), {@code fields}, os
   * subcampos, só no grupo (ADR 0041), e {@code file}, o que o campo aceita,
   * só no de arquivo (ADR 0053).
   */
  record FieldEntry(String id, String label, String type, boolean required,
      List<String> options,
      @JsonInclude(JsonInclude.Include.NON_NULL) String itemType,
      @JsonInclude(JsonInclude.Include.NON_NULL) String key,
      @JsonInclude(JsonInclude.Include.NON_NULL) String visibleWhen,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldEntry> fields,
      @JsonInclude(JsonInclude.Include.NON_NULL) FileEntry file,
      @JsonInclude(JsonInclude.Include.NON_NULL) CheckEntry check) {
  }

  record CheckEntry(String connectionId, String path, String message,
      String whenUnavailable) {
  }

  record FileEntry(List<String> types, int maxBytes) {
  }

  record ItemEntry(int index, Object value) {
  }

  private FormEntries() {
  }

  static ItemEntry itemEntry(TaskForm.Item item) {
    return new ItemEntry(item.index(), item.value());
  }

  static TaskForm.Item itemOf(ItemEntry entry) {
    return new TaskForm.Item(entry.index(), entry.value());
  }

  static FormEntry formEntry(TaskForm form) {
    List<OptionEntry> choices = new ArrayList<>();
    for (TaskForm.Option option : form.choices()) {
      choices.add(new OptionEntry(option.id(), option.name()));
    }
    List<ExceptionEntry> exceptions = new ArrayList<>();
    for (TaskForm.ExceptionOption exception : form.exceptions()) {
      exceptions.add(exceptionEntry(exception));
    }
    return new FormEntry(form.kind().value(), form.resolution().value(),
        choices, exceptions, fieldEntries(form.fields()),
        form.initialValues(),
        form.item().map(FormEntries::itemEntry).orElse(null),
        form.description().orElse(null),
        RepetitionEntry.of(form.repetition()));
  }

  static ExceptionEntry exceptionEntry(
      TaskForm.ExceptionOption exception) {
    return new ExceptionEntry(exception.id(), exception.name(),
        exception.interrupting());
  }

  static TaskForm.ExceptionOption exceptionOf(ExceptionEntry entry) {
    return new TaskForm.ExceptionOption(entry.id(), entry.name(),
        entry.interrupting());
  }

  private static List<FieldEntry> fieldEntries(
      List<TaskForm.FormField> fields) {
    List<FieldEntry> entries = new ArrayList<>();
    for (TaskForm.FormField field : fields) {
      entries.add(new FieldEntry(field.id(), field.label(),
          field.type().value(), field.required(), field.options(),
          field.itemType().map(TaskForm.ItemType::value).orElse(null),
          field.key().orElse(null), field.visibleWhen().orElse(null),
          fieldEntries(field.fields()),
          field.file()
              .map(file -> new FileEntry(file.types(), file.maxBytes()))
              .orElse(null),
          field.check()
              .map(check -> new CheckEntry(check.connectionId(), check.path(),
                  check.message(), check.whenUnavailable()))
              .orElse(null)));
    }
    return entries;
  }

  static TaskForm formOf(FormEntry entry) {
    List<TaskForm.Option> choices = new ArrayList<>();
    for (OptionEntry option : entry.choices()) {
      choices.add(new TaskForm.Option(option.id(), option.name()));
    }
    List<TaskForm.ExceptionOption> exceptions = new ArrayList<>();
    for (ExceptionEntry exception : entry.exceptions()) {
      exceptions.add(exceptionOf(exception));
    }
    return new TaskForm(
        RunTable.stored(TaskForm.StepKind.values(), TaskForm.StepKind::value,
            entry.kind()),
        RunTable.stored(TaskForm.Resolution.values(),
            TaskForm.Resolution::value, entry.resolution()),
        choices, exceptions, fieldsOf(entry.fields()), entry.initialValues(),
        Optional.ofNullable(entry.item()).map(FormEntries::itemOf),
        Optional.ofNullable(entry.description()), TaskBriefing.NONE,
        RepetitionEntry.read(entry.repetition()));
  }

  /** NOTE: sem {@code entries}, o campo não é um grupo e não tem subcampos. */
  private static List<TaskForm.FormField> fieldsOf(List<FieldEntry> entries) {
    if (entries == null) {
      return List.of();
    }
    List<TaskForm.FormField> fields = new ArrayList<>();
    for (FieldEntry field : entries) {
      fields.add(new TaskForm.FormField(field.id(), field.label(),
          RunTable.stored(TaskForm.FieldType.values(),
              TaskForm.FieldType::value, field.type()),
          field.required(), field.options(),
          Optional.ofNullable(field.itemType())
              .map(itemType -> RunTable.stored(TaskForm.ItemType.values(),
                  TaskForm.ItemType::value, itemType)),
          Optional.ofNullable(field.key()),
          Optional.ofNullable(field.visibleWhen()), fieldsOf(field.fields()),
          Optional.ofNullable(field.file())
              .map(file -> new FileRules(file.types(), file.maxBytes())),
          Optional.ofNullable(field.check())
              .map(check -> new FieldCheck(check.connectionId(), check.path(),
                  check.message(), check.whenUnavailable()))));
    }
    return fields;
  }
}
