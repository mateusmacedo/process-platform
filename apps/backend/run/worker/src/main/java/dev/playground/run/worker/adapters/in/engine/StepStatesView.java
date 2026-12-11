package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.graph.domain.model.RunLevel;
import dev.playground.process.graph.domain.model.RunState;
import dev.playground.process.graph.domain.model.RunStepData;
import dev.playground.process.graph.domain.model.RunStepStates;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
 * anterior aos dados do processo, e vira vazio.
 */
public record StepStatesView(Map<String, String> states,
    List<String> takenExits, Map<String, StepDataView> data) {

  /**
   * O que uma etapa deixou: os valores pela chave, o nome da saída seguida e
   * a observação (os dois podem faltar) e as entradas do subprocesso.
   */
  public record StepDataView(Map<String, Object> values, String exit,
      String note, Map<String, Object> inputs) {

    public StepDataView {
      values = ordered(values);
      inputs = ordered(inputs);
    }

    static StepDataView of(RunStepData data) {
      return new StepDataView(data.values(), data.exit(), data.note(),
          data.inputs());
    }
  }

  public StepStatesView {
    states = ordered(states);
    takenExits = List.copyOf(takenExits);
    data = ordered(data);
  }

  static StepStatesView of(RunLevel plan, RunState state) {
    Map<String, String> states = new LinkedHashMap<>();
    for (Map.Entry<String, RunStepStates.State> entry : RunStepStates
        .of(plan, state).entrySet()) {
      states.put(entry.getKey(), entry.getValue().name()
          .toLowerCase(Locale.ROOT));
    }
    Map<String, StepDataView> data = new LinkedHashMap<>();
    for (Map.Entry<String, RunStepData> entry : state.data().entrySet()) {
      data.put(entry.getKey(), StepDataView.of(entry.getValue()));
    }
    return new StepStatesView(states, state.takenExits(), data);
  }

  private static <V> Map<String, V> ordered(Map<String, V> values) {
    if (values == null) {
      return Map.of();
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
