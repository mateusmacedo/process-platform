package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunProgress;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.RunStepStates;

/**
 * O estado e os dados de cada etapa depois de um passo do interpretador, na
 * forma que vai à atividade: o estado pelo endereço da etapa
 * ({@code active}, {@code waiting} ou {@code done}) e as saídas percorridas,
 * pela mesma regra da simulação ({@link RunStepStates}), e o que cada etapa
 * deixou para as seguintes ({@code RunState.data}).
 *
 * <p>
 * WHY: {@code states} e {@code data} guardam a ordem de inserção, e não a de
 * um {@code Map.copyOf}, porque a atividade tira o hash do pedido do JSON da
 * projeção, e a mesma projeção tentada de novo em outro processo tem de dar o
 * mesmo hash.
 *
 * <p>
 * NOTE: {@code data} falta ({@code null}) na projeção pedida por um workflow
 * anterior aos dados do processo, e vira vazio; {@code progress} (o
 * andamento de cada Laço em curso, ADR 0041) também, na projeção anterior ao
 * Laço.
 *
 * <p>
 * WHY: sem Laço em curso, {@code progress} sai do JSON, e a projeção dos
 * desenhos sem Laço fica igual à dos históricos gravados, com o mesmo hash
 * do pedido.
 */
public record StepStatesView(Map<String, String> states,
    List<String> takenExits, Map<String, StepDataView> data,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, ProgressView> progress) {

  /** O andamento de uma etapa que repete: o feito e o total. */
  public record ProgressView(int done, int total) {
  }

  /**
   * O que uma etapa deixou: os valores pela chave, o nome da saída seguida e
   * a observação (os dois podem faltar) e as entradas do subprocesso.
   */
  public record StepDataView(Map<String, Object> values, String exit,
      String note, Map<String, Object> inputs,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uncheckedFields) {

    /** O dado sem campo que passou sem conferência. */
    public StepDataView(Map<String, Object> values, String exit, String note,
        Map<String, Object> inputs) {
      this(values, exit, note, inputs, List.of());
    }

    public StepDataView {
      uncheckedFields = uncheckedFields == null
          ? List.of()
          : List.copyOf(uncheckedFields);
      values = ordered(values);
      inputs = ordered(inputs);
    }

    static StepDataView of(RunStepData data, List<String> uncheckedFields) {
      return new StepDataView(data.values(), data.exit(), data.note(),
          data.inputs(), uncheckedFields);
    }
  }

  public StepStatesView {
    states = ordered(states);
    takenExits = List.copyOf(takenExits);
    data = ordered(data);
    progress = ordered(progress);
  }

  static StepStatesView of(RunLevel plan, RunState state,
      UncheckedMarks unchecked) {
    Map<String, String> states = new LinkedHashMap<>();
    for (Map.Entry<String, RunStepStates.State> entry : RunStepStates
        .of(plan, state).entrySet()) {
      states.put(entry.getKey(), entry.getValue().name()
          .toLowerCase(Locale.ROOT));
    }
    Map<String, StepDataView> data = new LinkedHashMap<>();
    for (Map.Entry<String, RunStepData> entry : state.data().entrySet()) {
      data.put(entry.getKey(), StepDataView.of(entry.getValue(),
          unchecked.of(entry.getValue())));
    }
    Map<String, ProgressView> progress = new LinkedHashMap<>();
    RunProgress.of(plan, state).forEach((step, counted) -> progress
        .put(step, new ProgressView(counted.done(), counted.total())));
    return new StepStatesView(states, state.takenExits(), data, progress);
  }

  private static <V> Map<String, V> ordered(Map<String, V> values) {
    if (values == null) {
      return Map.of();
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
