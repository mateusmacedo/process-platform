package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * O que a pessoa lê na tarefa humana e na aprovação além do formulário: o
 * assunto, a prioridade, as instruções e o resultado esperado do desenho, e
 * os dados do processo no escopo da etapa quando a tarefa abriu.
 *
 * <p>
 * NOTE: o que o desenho não define ou não se calcula falta no JSON, e o
 * {@code task} usa o padrão dele.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TaskBriefView(String subject, Integer priority,
    String instructions, String expectedResult, DataView data) {

  /** A tarefa sem nada além do formulário. */
  static final TaskBriefView NONE = new TaskBriefView(null, null, null, null,
      null);

  TaskBriefView withData(DataView shown) {
    return new TaskBriefView(subject, priority, instructions, expectedResult,
        shown);
  }

  /**
   * As entradas do subprocesso dono do nível e o que cada etapa deixou, na
   * ordem em que deixou.
   *
   * <p>
   * NOTE: {@code omittedFields} conta os campos que não couberam no teto
   * ({@code TaskBriefViews}), e falta quando coube tudo.
   */
  public record DataView(List<DataFieldView> inputs, List<DataStepView> steps,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) int omittedFields) {

    public DataView {
      inputs = List.copyOf(inputs);
      steps = List.copyOf(steps);
    }
  }

  /** O que uma etapa deixou, com o endereço e o nome dela. */
  public record DataStepView(String step, String name,
      List<DataFieldView> fields) {

    public DataStepView {
      fields = List.copyOf(fields);
    }
  }

  /**
   * Um dado com o rótulo e o tipo; {@code itemType} só existe na lista e
   * {@code fields}, os subcampos, só no grupo.
   */
  public record DataFieldView(String id, String label, String type,
      @JsonInclude(JsonInclude.Include.NON_NULL) String itemType,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<SubfieldView> fields,
      Object value) {

    public DataFieldView {
      fields = fields == null ? List.of() : List.copyOf(fields);
    }
  }

  /** Um subcampo do grupo, na ordem do desenho. */
  public record SubfieldView(String id, String label, String type) {
  }
}
