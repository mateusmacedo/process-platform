package dev.playground.run.persistence;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.playground.run.core.domain.model.Activation;
import dev.playground.run.core.domain.model.ActivationId;
import dev.playground.run.core.domain.model.Closing;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.Intervention;
import dev.playground.run.core.domain.model.Outcome;
import dev.playground.run.core.domain.model.StepStates;
import dev.playground.run.core.domain.model.TaskForm;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * As partes aninhadas da execução, gravadas como texto JSON no item dela: as
 * etapas em curso, o estado e os dados de cada etapa, o pedido de intervenção
 * pendente e o encerramento. Os opcionais vazios ficam nulos no JSON.
 *
 * <p>
 * NOTE: o estado das etapas gravado antes dos dados do processo não tem
 * {@code data}, e a leitura o devolve sem dados; o gravado antes do Laço não
 * tem {@code progress}, e a leitura o devolve sem andamento.
 */
final class RunParts {

  /**
   * NOTE: {@code item} só existe na tarefa de um item de um "para cada" e
   * sai do JSON nas demais.
   */
  record ActivationEntry(String id, String step, String stepName,
      String waiting, String milestone,
      @JsonInclude(JsonInclude.Include.NON_NULL) ItemEntry item) {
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
      Map<String, Object> inputs) {
  }

  record InterventionEntry(String kind, String by, String reason,
      String request, String at) {
  }

  record ClosingEntry(String cause, String outcomeKind, String outcomeLabel,
      String reason, String at) {
  }

  private RunParts() {
  }

  static String activations(List<Activation> activations) {
    List<ActivationEntry> entries = new ArrayList<>();
    for (Activation activation : activations) {
      entries.add(new ActivationEntry(activation.id().value(),
          activation.step(), activation.stepName(),
          activation.waiting().name(), activation.milestone().orElse(null),
          activation.item()
              .map(item -> new ItemEntry(item.index(), item.value()))
              .orElse(null)));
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
              .map(item -> new TaskForm.Item(item.index(), item.value()))));
    }
    return activations;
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
          stepData.inputs()));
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
          Optional.ofNullable(stepData.note()), stepData.inputs()));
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
        closing.reason().orElse(null), closing.at().toString()));
  }

  static Closing closing(String json) {
    ClosingEntry entry = JsonText.read(json, ClosingEntry.class);
    Closing.Cause cause = RunTable.stored(Closing.Cause.values(),
        Closing.Cause::value, entry.cause());
    return new Closing(cause, outcomeOf(entry),
        Optional.ofNullable(entry.reason()), Instant.parse(entry.at()));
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
