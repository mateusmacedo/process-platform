package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.IncidentResolution;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.Termination;

/**
 * As partes aninhadas da execução, gravadas como texto JSON no item dela: as
 * etapas em curso, os incidentes, o estado e os dados de cada etapa, o pedido
 * de intervenção pendente e o encerramento. Os opcionais vazios ficam nulos
 * no JSON.
 *
 * <p>
 * NOTE: o estado das etapas gravado antes dos dados do processo não tem
 * {@code data}, e a leitura o devolve sem dados; o gravado antes do Laço não
 * tem {@code progress}, e a leitura o devolve sem andamento.
 */
final class RunParts {

  /**
   * NOTE: {@code item} só existe na tarefa de um item de um "para cada";
   * {@code dueAt}, na espera por tempo e na espera por sinal ou por mensagem
   * com prazo; e
   * {@code eventName} e {@code signalReceivedAt}, na espera por sinal; e
   * {@code incidentId}, na etapa parada num incidente; e
   * {@code childRunId}, na etapa que espera a execução filha;
   * {@code compensationOf}, na tarefa de compensação; e
   * {@code activityTitle}, o título da atividade, na etapa que espera o
   * worker; e {@code repetition}, na tarefa da etapa que se repete. Todos saem
   * do JSON
   * quando faltam, e a ativação gravada antes deles é lida sem eles.
   */
  record ActivationEntry(String id, String step, String stepName,
      String waiting, String milestone,
      @JsonInclude(JsonInclude.Include.NON_NULL) ItemEntry item,
      @JsonInclude(JsonInclude.Include.NON_NULL) String dueAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) String eventName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String signalReceivedAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) String incidentId,
      @JsonInclude(JsonInclude.Include.NON_NULL) String childRunId,
      @JsonInclude(JsonInclude.Include.NON_NULL) String compensationOf,
      @JsonInclude(JsonInclude.Include.NON_NULL) String activityTitle,
      @JsonInclude(JsonInclude.Include.NON_NULL) RepetitionEntry repetition) {
  }

  /**
   * NOTE: {@code milestone} só existe na vaga vencida, {@code form}, na
   * tarefa, {@code resolution}, no resolvido, {@code detail}, na atividade e
   * no erro sem captura, e {@code acceptsFailure}, no efeito incerto que pode
   * virar falha.
   */
  record IncidentEntry(String id, String activationId, String step,
      String stepName, String cause, String state, String openedAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) String milestone,
      @JsonInclude(JsonInclude.Include.NON_NULL) FormEntry form,
      @JsonInclude(JsonInclude.Include.NON_NULL) ResolutionEntry resolution,
      @JsonInclude(JsonInclude.Include.NON_NULL) DetailEntry detail,
      @JsonInclude(JsonInclude.Include.NON_NULL) Boolean acceptsFailure) {
  }

  /**
   * NOTE: {@code code} falta no efeito incerto e no erro informados sem
   * código.
   */
  record DetailEntry(
      @JsonInclude(JsonInclude.Include.NON_NULL) String code,
      String message) {
  }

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

  /** NOTE: sem {@code assignee}, a reatribuição é para qualquer membro. */
  record ResolutionEntry(String kind, String exit, Map<String, Object> values,
      AssigneeEntry assignee, String note, String by, String request,
      String at) {
  }

  record AssigneeEntry(String kind, String id) {
  }

  record ItemEntry(int index, Object value) {
  }

  /**
   * WHY: sem Laço em curso, o andamento sai do JSON, e o item da execução
   * sem Laço fica igual ao gravado antes dele.
   */
  record StepStatesEntry(Map<String, String> states,
      List<String> takenExits, Map<String, StepDataEntry> data,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, ProgressEntry> progress) {
  }

  record ProgressEntry(int done, int total) {
  }

  record StepDataEntry(Map<String, Object> values, String exit, String note,
      Map<String, Object> inputs,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uncheckedFields) {
  }

  record InterventionEntry(String kind, String by, String reason,
      String request, String at) {
  }

  /**
   * NOTE: {@code termination} só existe na execução que um Fim de término
   * encerrou, e sai do JSON nas demais.
   */
  record ClosingEntry(String cause, String outcomeKind, String outcomeLabel,
      String reason, String at,
      @JsonInclude(JsonInclude.Include.NON_NULL) TerminationEntry termination) {
  }

  record TerminationEntry(String step, String name) {
  }

  /**
   * NOTE: {@code signal} sai do JSON na escuta de qualquer sinal, e
   * {@code exception}, a borda que escuta, na espera da própria etapa.
   */
  record SignalEntry(String step, String stepName, String token,
      @JsonInclude(JsonInclude.Include.NON_NULL) String signal,
      @JsonInclude(JsonInclude.Include.NON_NULL) ExceptionEntry exception) {
  }

  /**
   * NOTE: {@code exception}, a borda que espera, sai do JSON na espera da
   * própria etapa, {@code requestedAt}, na que não teve mensagem registrada
   * pela API, e {@code keys}, na que casa só pelo nome.
   */
  record MessageEntry(String step, String stepName, String token,
      String message,
      @JsonInclude(JsonInclude.Include.NON_NULL) ExceptionEntry exception,
      @JsonInclude(JsonInclude.Include.NON_NULL) String requestedAt,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<CorrelationEntries.AwaitedKeyEntry> keys) {
  }

  private RunParts() {
  }

  static String signals(List<SignalListener> listeners) {
    List<SignalEntry> entries = new ArrayList<>();
    for (SignalListener listener : listeners) {
      SignalSubscription subscription = listener.subscription();
      entries.add(new SignalEntry(subscription.step(), listener.stepName(),
          subscription.token(), subscription.signal(),
          listener.exception().map(RunParts::exceptionEntry).orElse(null)));
    }
    return JsonText.write(entries);
  }

  static List<SignalListener> signals(String json) {
    List<SignalListener> listeners = new ArrayList<>();
    for (SignalEntry entry : JsonText.read(json, SignalEntry[].class)) {
      listeners.add(new SignalListener(
          new SignalSubscription(entry.step(), entry.token(), entry.signal()),
          entry.stepName(),
          Optional.ofNullable(entry.exception()).map(RunParts::exceptionOf)));
    }
    return listeners;
  }

  static String messages(List<MessageListener> listeners) {
    return JsonText.write(
        listeners.stream().map(RunParts::messageEntry).toList());
  }

  private static MessageEntry messageEntry(MessageListener listener) {
    MessageSubscription wait = listener.subscription();
    return new MessageEntry(wait.step(), listener.stepName(), wait.token(),
        wait.message(),
        listener.exception().map(RunParts::exceptionEntry).orElse(null),
        listener.requestedAt().map(Instant::toString).orElse(null),
        CorrelationEntries.awaitedEntriesOf(wait.keys()));
  }

  static List<MessageListener> messages(String json) {
    return Stream.of(JsonText.read(json, MessageEntry[].class))
        .map(RunParts::messageListener).toList();
  }

  private static MessageListener messageListener(MessageEntry entry) {
    return new MessageListener(
        new MessageSubscription(entry.step(), entry.token(), entry.message(),
            CorrelationEntries.awaitedKeysOf(entry.keys())),
        entry.stepName(),
        Optional.ofNullable(entry.exception()).map(RunParts::exceptionOf),
        Optional.ofNullable(entry.requestedAt()).map(Instant::parse));
  }

  static String activations(List<Activation> activations) {
    List<ActivationEntry> entries = new ArrayList<>();
    for (Activation activation : activations) {
      entries.add(new ActivationEntry(activation.id().value(),
          activation.step(), activation.stepName(),
          activation.waiting().name(), activation.milestone().orElse(null),
          activation.item()
              .map(item -> new ItemEntry(item.index(), item.value()))
              .orElse(null),
          activation.dueAt().map(Instant::toString).orElse(null),
          activation.eventName().orElse(null),
          activation.signalReceivedAt().map(Instant::toString)
              .orElse(null),
          activation.incident().map(IncidentId::value).orElse(null),
          activation.childRun().map(RunId::value).orElse(null),
          activation.compensationOf().orElse(null),
          activation.activityTitle().orElse(null),
          RepetitionEntry.of(activation.repetition())));
    }
    return JsonText.write(entries);
  }

  static List<Activation> activations(String json) {
    List<Activation> activations = new ArrayList<>();
    for (ActivationEntry entry : JsonText.read(json,
        ActivationEntry[].class)) {
      Activation.Waiting waiting = RunTable.stored(
          Activation.Waiting.values(), Activation.Waiting::name,
          entry.waiting());
      activations.add(new Activation(new ActivationId(entry.id()),
          entry.step(), entry.stepName(), waiting,
          Optional.ofNullable(entry.milestone()),
          Optional.ofNullable(entry.item())
              .map(item -> new TaskForm.Item(item.index(), item.value())),
          Optional.ofNullable(entry.dueAt()).map(Instant::parse),
          Optional.ofNullable(entry.eventName()),
          Optional.ofNullable(entry.signalReceivedAt()).map(Instant::parse),
          Optional.ofNullable(entry.incidentId()).map(IncidentId::new),
          Optional.ofNullable(entry.childRunId()).map(RunId::new),
          Optional.ofNullable(entry.compensationOf()),
          Optional.ofNullable(entry.activityTitle()),
          RepetitionEntry.read(entry.repetition())));
    }
    return activations;
  }

  static String incidents(List<Incident> incidents) {
    List<IncidentEntry> entries = new ArrayList<>();
    for (Incident incident : incidents) {
      entries.add(incidentEntry(incident));
    }
    return JsonText.write(entries);
  }

  static List<Incident> incidents(String json) {
    List<Incident> incidents = new ArrayList<>();
    for (IncidentEntry entry : JsonText.read(json, IncidentEntry[].class)) {
      incidents.add(incidentOf(entry));
    }
    return incidents;
  }

  static String incident(Incident incident) {
    return JsonText.write(incidentEntry(incident));
  }

  static Incident incident(String json) {
    return incidentOf(JsonText.read(json, IncidentEntry.class));
  }

  private static IncidentEntry incidentEntry(Incident incident) {
    return new IncidentEntry(incident.id().value(),
        incident.activation().value(), incident.step(), incident.stepName(),
        incident.cause().value(), incident.state().value(),
        incident.openedAt().toString(), incident.milestone().orElse(null),
        incident.form().map(RunParts::formEntry).orElse(null),
        incident.resolution().map(RunParts::resolutionEntry).orElse(null),
        incident.detail().map(detail -> new DetailEntry(
            detail.code().orElse(null), detail.message())).orElse(null),
        incident.acceptsFailure() ? Boolean.TRUE : null);
  }

  private static Incident incidentOf(IncidentEntry entry) {
    return new Incident(new IncidentId(entry.id()),
        new ActivationId(entry.activationId()), entry.step(),
        entry.stepName(),
        RunTable.stored(Incident.Cause.values(), Incident.Cause::value,
            entry.cause()),
        RunTable.stored(Incident.State.values(), Incident.State::value,
            entry.state()),
        Instant.parse(entry.openedAt()),
        Optional.ofNullable(entry.milestone()),
        Optional.ofNullable(entry.form()).map(RunParts::formOf),
        Optional.ofNullable(entry.resolution()).map(RunParts::resolutionOf),
        Optional.ofNullable(entry.detail())
            .map(detail -> new Incident.Detail(
                Optional.ofNullable(detail.code()), detail.message())),
        Boolean.TRUE.equals(entry.acceptsFailure()));
  }

  private static FormEntry formEntry(TaskForm form) {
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
        form.item().map(item -> new ItemEntry(item.index(), item.value()))
            .orElse(null),
        form.description().orElse(null),
        RepetitionEntry.of(form.repetition()));
  }

  private static ExceptionEntry exceptionEntry(
      TaskForm.ExceptionOption exception) {
    return new ExceptionEntry(exception.id(), exception.name(),
        exception.interrupting());
  }

  private static TaskForm.ExceptionOption exceptionOf(ExceptionEntry entry) {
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

  private static TaskForm formOf(FormEntry entry) {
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
        Optional.ofNullable(entry.item())
            .map(item -> new TaskForm.Item(item.index(), item.value())),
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

  private static ResolutionEntry resolutionEntry(
      IncidentResolution resolution) {
    return new ResolutionEntry(resolution.kind().value(),
        resolution.exit().orElse(null), resolution.values(),
        resolution.assignee()
            .map(assignee -> new AssigneeEntry(assignee.kind().value(),
                assignee.id()))
            .orElse(null),
        resolution.note().orElse(null), resolution.by().value(),
        resolution.request().value(), resolution.at().toString());
  }

  private static IncidentResolution resolutionOf(ResolutionEntry entry) {
    return new IncidentResolution(
        RunTable.stored(ResolutionKind.values(), ResolutionKind::value,
            entry.kind()),
        Optional.ofNullable(entry.exit()), entry.values(),
        Optional.ofNullable(entry.assignee())
            .map(assignee -> new TaskAssignee(
                RunTable.stored(TaskAssignee.Kind.values(),
                    TaskAssignee.Kind::value, assignee.kind()),
                assignee.id())),
        Optional.ofNullable(entry.note()), RunTable.actor(entry.by()),
        new IdempotencyKey(entry.request()), Instant.parse(entry.at()));
  }

  static String steps(StepStates steps) {
    Map<String, String> states = new LinkedHashMap<>();
    for (Map.Entry<String, StepStates.State> entry : steps.states()
        .entrySet()) {
      states.put(entry.getKey(), entry.getValue().value());
    }
    Map<String, StepDataEntry> data = new LinkedHashMap<>();
    for (Map.Entry<String, StepStates.StepData> entry : steps.data()
        .entrySet()) {
      StepStates.StepData stepData = entry.getValue();
      data.put(entry.getKey(), new StepDataEntry(stepData.values(),
          stepData.exit().orElse(null), stepData.note().orElse(null),
          stepData.inputs(), stepData.uncheckedFields()));
    }
    Map<String, ProgressEntry> progress = new LinkedHashMap<>();
    steps.progress().forEach((step, counted) -> progress.put(step,
        new ProgressEntry(counted.done(), counted.total())));
    return JsonText.write(
        new StepStatesEntry(states, steps.takenExits(), data, progress));
  }

  static StepStates steps(String json) {
    StepStatesEntry entry = JsonText.read(json, StepStatesEntry.class);
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    for (Map.Entry<String, String> stored : entry.states().entrySet()) {
      states.put(stored.getKey(), RunTable.stored(StepStates.State.values(),
          StepStates.State::value, stored.getValue()));
    }
    return new StepStates(states, entry.takenExits(), dataOf(entry.data()),
        progressOf(entry.progress()));
  }

  private static Map<String, StepStates.Progress> progressOf(
      Map<String, ProgressEntry> stored) {
    Map<String, StepStates.Progress> progress = new LinkedHashMap<>();
    if (stored == null) {
      return progress;
    }
    stored.forEach((step, counted) -> progress.put(step,
        new StepStates.Progress(counted.done(), counted.total())));
    return progress;
  }

  private static Map<String, StepStates.StepData> dataOf(
      Map<String, StepDataEntry> stored) {
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    if (stored == null) {
      return data;
    }
    for (Map.Entry<String, StepDataEntry> entry : stored.entrySet()) {
      StepDataEntry stepData = entry.getValue();
      data.put(entry.getKey(), new StepStates.StepData(stepData.values(),
          Optional.ofNullable(stepData.exit()),
          Optional.ofNullable(stepData.note()), stepData.inputs(),
          Optional.ofNullable(stepData.uncheckedFields()).orElse(List.of())));
    }
    return data;
  }

  static String intervention(Intervention intervention) {
    return JsonText.write(new InterventionEntry(intervention.kind().name(),
        intervention.by().value(), intervention.reason().orElse(null),
        intervention.request().value(), intervention.at().toString()));
  }

  static Intervention intervention(String json) {
    InterventionEntry entry = JsonText.read(json, InterventionEntry.class);
    Intervention.Kind kind = RunTable.stored(Intervention.Kind.values(),
        Intervention.Kind::name, entry.kind());
    return new Intervention(kind, RunTable.actor(entry.by()),
        Optional.ofNullable(entry.reason()),
        new IdempotencyKey(entry.request()), Instant.parse(entry.at()));
  }

  static String closing(Closing closing) {
    Optional<Outcome> outcome = closing.outcome();
    return JsonText.write(new ClosingEntry(closing.cause().value(),
        outcome.map(found -> found.kind().value()).orElse(null),
        outcome.map(Outcome::label).orElse(null),
        closing.reason().orElse(null), closing.at().toString(),
        closing.termination()
            .map(by -> new TerminationEntry(by.step(), by.name()))
            .orElse(null)));
  }

  static Closing closing(String json) {
    ClosingEntry entry = JsonText.read(json, ClosingEntry.class);
    Closing.Cause cause = RunTable.stored(Closing.Cause.values(),
        Closing.Cause::value, entry.cause());
    return new Closing(cause, outcomeOf(entry),
        Optional.ofNullable(entry.reason()), Instant.parse(entry.at()),
        Optional.ofNullable(entry.termination())
            .map(by -> new Termination(by.step(), by.name())));
  }

  private static Optional<Outcome> outcomeOf(ClosingEntry entry) {
    if (entry.outcomeKind() == null) {
      return Optional.empty();
    }
    Outcome.Kind kind = RunTable.stored(Outcome.Kind.values(),
        Outcome.Kind::value, entry.outcomeKind());
    return Optional.of(new Outcome(kind, entry.outcomeLabel()));
  }
}
