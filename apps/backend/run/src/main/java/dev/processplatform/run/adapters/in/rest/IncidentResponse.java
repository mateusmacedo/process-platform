package dev.processplatform.run.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * NOTE: o incidente como a API o mostra (ADR 0043): a execução e a ativação
 * que parou, a etapa, a origem, o estado, o instante em que abriu, as
 * resoluções que ele aceita agora ({@code retry}, {@code skip},
 * {@code confirm}, {@code reassign} e {@code fail}; nenhuma fora do aberto), o
 * marco (só na espera por vaga vencida) e,
 * na tarefa vencida, o formulário dela no formato do {@code task}
 * ({@code resolution}, {@code choices}, {@code fields} e
 * {@code initialValues}), para o {@code confirm} e as saídas do
 * {@code skip}; no incidente de marco, {@code resolution} não aparece e as
 * listas vêm vazias. Na atividade que falhou ({@code activity-failed}) ou
 * ficou com o efeito incerto ({@code uncertain-effect}, ADR 0044), o
 * formulário traz os campos do resultado da atividade, para o
 * {@code confirm}, e {@code detail} traz o motivo que o worker deu: o
 * código estável ({@code secret_missing}, {@code http_client_error}), que
 * pode faltar no efeito incerto, e a mensagem. No erro sem captura
 * ({@code unhandled-error}), {@code detail} traz o erro lançado, e só o
 * {@code confirm}, sem valores, encerra o caminho; no ciclo que passou do
 * máximo de voltas ({@code cycle-limit}, ADR 0041), {@code detail} diz quantas
 * foram, e só o {@code retry} zera a conta e segue; na origem da repetição
 * que não se calculou ({@code repetition-input}), {@code detail} diz por quê,
 * e só o {@code retry} a calcula de novo. Na borda que se repete
 * ({@code timer-not-evaluated}, que só aceita {@code skip}, e
 * {@code history-limit}, que só aceita {@code retry}), {@code detail} diz por
 * que ela parou; nas outras origens, é nulo. Mais o cartão, o quadro, o
 * processo e a versão de origem. {@code repetition}, a instância, só aparece
 * na tarefa vencida da etapa que se repete, e nela o {@code skip} não leva
 * saída.
 */
public record IncidentResponse(String incidentId, String runId,
    String activationId, String step, String stepName,
    @Schema(enumeration = {
        "task-expired", "capacity-expired", "child-failed",
        "activity-failed", "uncertain-effect", "unhandled-error",
        "cycle-limit", "repetition-input", "timer-not-evaluated",
        "history-limit"}) String cause,
    @Schema(enumeration = {"open", "resolved", "closed"}) String state,
    @Schema(format = "date-time") String openedAt,
    List<String> allowedResolutions,
    @Schema(nullable = true) String milestone,
    @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
        "complete", "choose"}) String resolution,
    List<StepOption> choices, List<StepField> fields,
    Map<String, Object> initialValues, String cardId, String boardId,
    String processId, int processVersion,
    @Schema(nullable = true) String processName,
    @Schema(nullable = true) IncidentDetail detail,
    @JsonInclude(JsonInclude.Include.NON_NULL) RunRepetitionResponse repetition) {

  /**
   * O motivo da falha da atividade, como o worker o deu: {@code code} falta
   * no efeito incerto informado sem código.
   */
  public record IncidentDetail(@Schema(nullable = true) String code,
      String message) {
  }

  /** Uma saída da etapa, pelo id no desenho e o nome na tela. */
  public record StepOption(String id, String name) {
  }

  /**
   * Um campo da etapa, como o {@code task} o mostra: {@code options} só
   * aparece no campo de lista de opções, {@code itemType}, só no campo de
   * lista, {@code fields}, os subcampos que cada linha repete, só no grupo
   * (ADR 0041), {@code file}, os tipos e o tamanho aceitos, só no campo de
   * arquivo (ADR 0053), {@code visibleWhen}, a regra que mostra o campo, só no campo
   * que tem uma, e {@code key}, o nome que as regras citam, só no formulário
   * com alguma regra (ADR 0019); {@code check}, a conferência por API, só no
   * campo de texto que a tem (ADR 0054).
   */
  public record StepField(String id, String label,
      @Schema(enumeration = {
          "text", "long-text", "number", "date", "choice",
          "checkbox", "list", "group", "file"}) String type,
      boolean required,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> options,
      @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
          "text", "number", "date"}) String itemType,
      @JsonInclude(JsonInclude.Include.NON_NULL) String key,
      @JsonInclude(JsonInclude.Include.NON_NULL) String visibleWhen,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<StepField> fields,
      @JsonInclude(JsonInclude.Include.NON_NULL) FileLimits file,
      @JsonInclude(JsonInclude.Include.NON_NULL) Check check) {
  }

  /** A conferência do valor numa API, que a resolução não faz (ADR 0054). */
  public record Check(String connectionId, String path, String message,
      @Schema(enumeration = {
          "allow", "block"}) String whenUnavailable) {
  }

  /** Os tipos do catálogo e o tamanho máximo, em bytes (ADR 0053). */
  public record FileLimits(List<String> types, int maxBytes) {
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
        form.map(found -> fieldsOf(found.fields())).orElse(List.of()),
        form.map(TaskForm::initialValues).orElse(Map.of()),
        listed.card().value(), listed.board().value(),
        listed.process().processId(), listed.process().version(),
        listed.processName().orElse(null),
        incident.detail().map(detail -> new IncidentDetail(
            detail.code().orElse(null), detail.message())).orElse(null),
        form.flatMap(TaskForm::repetition).map(RunRepetitionResponse::of)
            .orElse(null));
  }

  private static List<StepOption> choicesOf(TaskForm form) {
    List<StepOption> choices = new ArrayList<>();
    for (TaskForm.Option option : form.choices()) {
      choices.add(new StepOption(option.id(), option.name()));
    }
    return choices;
  }

  private static List<StepField> fieldsOf(List<TaskForm.FormField> form) {
    List<StepField> fields = new ArrayList<>();
    for (TaskForm.FormField field : form) {
      fields.add(new StepField(field.id(), field.label(),
          field.type().value(), field.required(), field.options(),
          field.itemType().map(TaskForm.ItemType::value).orElse(null),
          field.key().orElse(null), field.visibleWhen().orElse(null),
          fieldsOf(field.fields()),
          field.file()
              .map(file -> new FileLimits(file.types(), file.maxBytes()))
              .orElse(null),
          field.check()
              .map(check -> new Check(check.connectionId(), check.path(),
                  check.message(), check.whenUnavailable()))
              .orElse(null)));
    }
    return fields;
  }
}
