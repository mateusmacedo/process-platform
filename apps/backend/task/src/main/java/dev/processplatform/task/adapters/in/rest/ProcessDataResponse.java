package dev.processplatform.task.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.task.core.domain.model.ProcessData;

/**
 * Os dados do processo no instante em que a tarefa abriu, só para leitura: as
 * entradas do subprocesso em que a etapa está ({@code inputs}, vazia fora de
 * um) e o que cada etapa anterior deixou ({@code steps}, na ordem em que
 * deixou). {@code omittedFields} conta os campos que ficaram de fora porque
 * não couberam no despacho da tarefa, e é zero quando veio tudo.
 */
public record ProcessDataResponse(List<DataField> inputs, List<DataStep> steps,
    @Schema(minimum = "0") int omittedFields) {

  /** O que uma etapa deixou, com o endereço e o nome dela. */
  public record DataStep(String step, String name, List<DataField> fields) {
  }

  /**
   * Um dado com o rótulo e o tipo; {@code itemType} só aparece na lista e
   * {@code fields}, os subcampos, só no grupo. {@code value} é texto, número,
   * marca ou lista: a dos itens, a das linhas do grupo (cada uma pelo id do
   * subcampo) ou a dos valores de um "para cada", com {@code null} no item sem
   * valor. O arquivo vem só pelo nome.
   */
  public record DataField(String id, String label,
      @Schema(enumeration = {
          "text", "long-text", "number", "date", "choice", "checkbox",
          "list", "group", "file"}) String type,
      @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
          "text", "number", "date"}) String itemType,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<DataSubfield> fields,
      Object value) {
  }

  /** Um subcampo do grupo, na ordem do desenho. */
  public record DataSubfield(String id, String label,
      @Schema(enumeration = {
          "text", "long-text", "number", "date", "choice", "checkbox", "list",
          "file"}) String type) {
  }

  static ProcessDataResponse of(ProcessData data) {
    List<DataStep> steps = new ArrayList<>();
    for (ProcessData.Step step : data.steps()) {
      steps.add(new DataStep(step.step(), step.name(),
          fields(step.fields())));
    }
    return new ProcessDataResponse(fields(data.inputs()), steps,
        data.omittedFields());
  }

  private static List<DataField> fields(List<ProcessData.Field> fields) {
    List<DataField> shown = new ArrayList<>();
    for (ProcessData.Field field : fields) {
      shown.add(new DataField(field.id(), field.label(), field.type(),
          field.itemType().orElse(null), subfields(field.fields()),
          field.value()));
    }
    return shown;
  }

  private static List<DataSubfield> subfields(
      List<ProcessData.Subfield> fields) {
    List<DataSubfield> shown = new ArrayList<>();
    for (ProcessData.Subfield field : fields) {
      shown.add(new DataSubfield(field.id(), field.label(), field.type()));
    }
    return shown;
  }
}
