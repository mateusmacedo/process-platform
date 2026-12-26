package dev.processplatform.task.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.domain.model.Decided;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskPresentation;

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

  /**
   * NOTE: {@code itemType} só existe no campo de lista; nulo nos demais e na
   * tarefa gravada antes dele. {@code key} e {@code visibleWhen} só existem no
   * formulário em que algum campo tem regra de exibição (ADR 0019), e
   * {@code fields}, os subcampos, só no grupo (ADR 0041), e {@code file}, só no de arquivo
   * (ADR 0053), e {@code check}, só no campo de texto conferido numa API
   * (ADR 0054); os cinco saem do JSON nos demais.
   */
  record FieldEntry(String id, String label, String type, boolean required,
      List<String> options, String itemType,
      @JsonInclude(JsonInclude.Include.NON_NULL) String key,
      @JsonInclude(JsonInclude.Include.NON_NULL) String visibleWhen,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldEntry> fields,
      @JsonInclude(JsonInclude.Include.NON_NULL) FileEntry file,
      @JsonInclude(JsonInclude.Include.NON_NULL) CheckEntry check) {
  }

  record CheckEntry(String connectionId, String path, String message,
      String whenUnavailable) {
  }

  /** O que o campo de arquivo aceita. */
  record FileEntry(List<String> types, int maxBytes) {
  }

  /**
   * NOTE: {@code initialValues} nulo é de uma tarefa gravada antes dos valores
   * iniciais, e o formulário dela começa vazio. {@code description} só existe
   * na tarefa com descrição (a de compensação) e sai do JSON nas demais, e
   * {@code subject}, {@code instructions} e {@code expectedResult}, só na
   * etapa em que o desenho os define; {@code repetition}, só na que se repete.
   */
  record FormEntry(String kind, String resolution, List<OptionEntry> choices,
      List<ExceptionEntry> exceptions, List<FieldEntry> fields,
      Map<String, Object> initialValues, ItemEntry item,
      @JsonInclude(JsonInclude.Include.NON_NULL) String description,
      @JsonInclude(JsonInclude.Include.NON_NULL) String subject,
      @JsonInclude(JsonInclude.Include.NON_NULL) String instructions,
      @JsonInclude(JsonInclude.Include.NON_NULL) String expectedResult,
      @JsonInclude(JsonInclude.Include.NON_NULL) RepetitionEntry repetition) {
  }

  /**
   * NOTE: {@code item} nulo é de uma tarefa que não é item de um "para cada"
   * ou que foi gravada antes dele.
   */
  record ItemEntry(int index, Object value) {
  }

  /**
   * NOTE: {@code uncheckedFields} só existe na decisão que passou sem a
   * conferência de algum campo, e falta nas gravadas antes dela.
   */
  record DecidedEntry(String action, List<String> exits,
      Map<String, Object> values, String note, String exception, String by,
      String at,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uncheckedFields) {
  }

  private TaskParts() {
  }

  static String form(TaskForm form) {
    TaskPresentation presentation = form.presentation();
    return JsonText.write(new FormEntry(form.kind().value(),
        form.resolution().value(), optionEntries(form.choices()),
        exceptionEntries(form.exceptions()), fieldEntries(form.fields()),
        form.initialValues(),
        form.item().map(item -> new ItemEntry(item.index(), item.value()))
            .orElse(null),
        form.description().orElse(null), presentation.subject().orElse(null),
        presentation.instructions().orElse(null),
        presentation.expectedResult().orElse(null),
        form.repetition().map(RepetitionEntry::of).orElse(null)));
  }

  static TaskForm form(String json) {
    FormEntry entry = JsonText.read(json, FormEntry.class);
    TaskForm.StepKind kind = TaskTable.stored(TaskForm.StepKind.values(),
        TaskForm.StepKind::value, entry.kind());
    TaskForm.Resolution resolution = TaskTable.stored(
        TaskForm.Resolution.values(), TaskForm.Resolution::value,
        entry.resolution());
    Map<String, Object> initials = entry.initialValues() == null
        ? Map.of()
        : entry.initialValues();
    Optional<TaskForm.Item> item = Optional.ofNullable(entry.item())
        .map(stored -> new TaskForm.Item(stored.index(), stored.value()));
    return new TaskForm(kind, resolution, options(entry.choices()),
        exceptions(entry.exceptions()), fields(entry.fields()), initials, item,
        Optional.ofNullable(entry.description()),
        new TaskPresentation(Optional.ofNullable(entry.subject()),
            Optional.ofNullable(entry.instructions()),
            Optional.ofNullable(entry.expectedResult())),
        RepetitionEntry.read(entry.repetition()));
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

  /** NOTE: sem {@code entries}, o campo não é um grupo e não tem subcampos. */
  private static List<TaskForm.FormField> fields(List<FieldEntry> entries) {
    if (entries == null) {
      return List.of();
    }
    List<TaskForm.FormField> fields = new ArrayList<>();
    for (FieldEntry field : entries) {
      TaskForm.FieldType type = TaskTable.stored(TaskForm.FieldType.values(),
          TaskForm.FieldType::value, field.type());
      fields.add(new TaskForm.FormField(field.id(), field.label(), type,
          field.required(), field.options(), itemTypeOf(field),
          Optional.ofNullable(field.key()),
          Optional.ofNullable(field.visibleWhen()),
          fields(field.fields()),
          Optional.ofNullable(field.file())
              .map(file -> new FileRules(file.types(), file.maxBytes())),
          Optional.ofNullable(field.check())
              .map(check -> new FieldCheck(check.connectionId(), check.path(),
                  check.message(), check.whenUnavailable()))));
    }
    return fields;
  }

  private static Optional<TaskForm.ItemType> itemTypeOf(FieldEntry field) {
    if (field.itemType() == null) {
      return Optional.empty();
    }
    return Optional.of(TaskTable.stored(TaskForm.ItemType.values(),
        TaskForm.ItemType::value, field.itemType()));
  }

  static String decided(Decided decided) {
    TaskDecision decision = decided.decision();
    return JsonText.write(new DecidedEntry(decision.action().value(),
        decision.exits(), decision.values(), decision.note().orElse(null),
        decision.exception().orElse(null), decided.by().value(),
        decided.at().toString(), decided.uncheckedFields()));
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
        Instant.parse(entry.at()),
        entry.uncheckedFields() == null ? List.of() : entry.uncheckedFields());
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
