package dev.playground.run.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.playground.run.core.domain.model.Incident;
import dev.playground.run.core.domain.model.ListedIncident;
import dev.playground.run.core.domain.model.ResolutionKind;
import dev.playground.run.core.domain.model.TaskForm;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * NOTE: o incidente como a API o mostra (ADR 0043): a execução e a ativação
 * que parou, a etapa, a origem, o estado, o instante em que abriu, as
 * resoluções que ele aceita agora ({@code retry}, {@code skip},
 * {@code confirm} e {@code reassign}; nenhuma fora do aberto), o marco (só na espera por vaga vencida) e,
 * na tarefa vencida, o formulário dela no formato do {@code task}
 * ({@code resolution}, {@code choices}, {@code fields} e
 * {@code initialValues}), para o {@code confirm} e as saídas do
 * {@code skip}; no incidente de marco, {@code resolution} não aparece e as
 * listas vêm vazias. Mais o cartão, o quadro, o processo e a versão de origem.
 */
public record IncidentResponse(String incidentId, String runId,
    String activationId, String step, String stepName,
    @Schema(enumeration = {
        "task-expired", "capacity-expired",
        "child-failed"}) String cause,
    @Schema(enumeration = {"open", "resolved", "closed"}) String state,
    @Schema(format = "date-time") String openedAt,
    List<String> allowedResolutions,
    @Schema(nullable = true) String milestone,
    @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
        "complete", "choose"}) String resolution,
    List<StepOption> choices, List<StepField> fields,
    Map<String, Object> initialValues, String cardId, String boardId,
    String processId, int processVersion,
    @Schema(nullable = true) String processName) {

  /** Uma saída da etapa, pelo id no desenho e o nome na tela. */
  public record StepOption(String id, String name) {
  }

  /**
   * Um campo da etapa, como o {@code task} o mostra: {@code options} só
   * aparece no campo de lista de opções, e {@code itemType}, só no campo de
   * lista.
   */
  public record StepField(String id, String label,
      @Schema(enumeration = {
          "text", "long-text", "number", "date", "choice",
          "checkbox", "list"}) String type,
      boolean required,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> options,
      @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
          "text", "number", "date"}) String itemType) {
  }

  static IncidentResponse of(ListedIncident listed) {
    Incident incident = listed.incident();
    Optional<TaskForm> form = incident.form();
    return new IncidentResponse(incident.id().value(), listed.run().value(),
        incident.activation().value(), incident.step(), incident.stepName(),
        incident.cause().value(), incident.state().value(),
        incident.openedAt().toString(),
        incident.allowedResolutions().stream().map(ResolutionKind::value)
            .toList(),
        incident.milestone().orElse(null),
        form.map(found -> found.resolution().value()).orElse(null),
        form.map(IncidentResponse::choicesOf).orElse(List.of()),
        form.map(IncidentResponse::fieldsOf).orElse(List.of()),
        form.map(TaskForm::initialValues).orElse(Map.of()),
        listed.card().value(), listed.board().value(),
        listed.process().processId(), listed.process().version(),
        listed.processName().orElse(null));
  }

  private static List<StepOption> choicesOf(TaskForm form) {
    List<StepOption> choices = new ArrayList<>();
    for (TaskForm.Option option : form.choices()) {
      choices.add(new StepOption(option.id(), option.name()));
    }
    return choices;
  }

  private static List<StepField> fieldsOf(TaskForm form) {
    List<StepField> fields = new ArrayList<>();
    for (TaskForm.FormField field : form.fields()) {
      fields.add(new StepField(field.id(), field.label(),
          field.type().value(), field.required(), field.options(),
          field.itemType().map(TaskForm.ItemType::value).orElse(null)));
    }
    return fields;
  }
}
