package dev.playground.run.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * O estado de cada etapa da execução, como o interpretador o deixou depois do
 * último passo projetado: a etapa em curso, a que espera os outros caminhos
 * numa junção e a já resolvida, pelo endereço dela no desenho, e as saídas já
 * percorridas, e o que cada etapa deixou para as seguintes lerem (os dados do
 * processo, ADR 0019). É o que o diagrama da execução marca e o que a seção
 * do cartão lista, com a mesma regra da simulação (ADR 0017 e ADR 0039).
 *
 * <p>
 * NOTE: a etapa que a execução ainda não alcançou fica fora de
 * {@code states}; {@code takenExits} guarda as chaves
 * {@code <endereço>:<saída>}, sem repetição, na ordem em que foram percorridas
 * pela primeira vez; {@code data} guarda os dados pelo endereço da etapa, na
 * ordem em que as etapas os deixaram.
 */
public record StepStates(Map<String, State> states, List<String> takenExits,
    Map<String, StepData> data) {

  public enum State {
    ACTIVE("active"),
    WAITING("waiting"),
    DONE("done");

    private final String value;

    State(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /**
   * O que uma etapa deixou: os valores pela chave do dado (os campos ou, no
   * subprocesso, as saídas declaradas), o nome da saída seguida, a observação
   * de quem agiu e as entradas que o subprocesso recebeu ao começar.
   *
   * <p>
   * NOTE: cada valor é texto, número ou verdadeiro e falso, como o
   * interpretador o guarda; o campo sem valor fica fora de {@code values}.
   */
  public record StepData(Map<String, Object> values, Optional<String> exit,
      Optional<String> note, Map<String, Object> inputs) {

    public StepData {
      values = checked(values, "values");
      Objects.requireNonNull(exit, "exit");
      Objects.requireNonNull(note, "note");
      inputs = checked(inputs, "inputs");
    }

    private static Map<String, Object> checked(Map<String, Object> values,
        String name) {
      Objects.requireNonNull(values, name);
      for (Map.Entry<String, Object> entry : values.entrySet()) {
        Texts.require(entry.getKey(), "a chave do dado");
        if (!isDataValue(entry.getValue())) {
          throw new IllegalArgumentException(
              "o dado não é texto, número nem verdadeiro e falso: "
                  + entry.getKey());
        }
      }
      return Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    private static boolean isDataValue(Object value) {
      return value instanceof String || value instanceof Number
          || value instanceof Boolean;
    }
  }

  public StepStates {
    Objects.requireNonNull(states, "states");
    for (Map.Entry<String, State> entry : states.entrySet()) {
      Texts.require(entry.getKey(), "a etapa");
      Objects.requireNonNull(entry.getValue(), "state");
    }
    states = Collections.unmodifiableMap(new LinkedHashMap<>(states));
    takenExits = List.copyOf(takenExits);
    Objects.requireNonNull(data, "data");
    for (Map.Entry<String, StepData> entry : data.entrySet()) {
      Texts.require(entry.getKey(), "a etapa");
      Objects.requireNonNull(entry.getValue(), "data");
    }
    data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
  }

  /**
   * As marcas de uma execução encerrada: as etapas resolvidas, as saídas
   * percorridas e os dados ficam, e nenhuma etapa segue em curso nem em
   * espera.
   */
  StepStates settled() {
    Map<String, State> done = new LinkedHashMap<>();
    for (Map.Entry<String, State> entry : states.entrySet()) {
      if (entry.getValue() == State.DONE) {
        done.put(entry.getKey(), State.DONE);
      }
    }
    return new StepStates(done, takenExits, data);
  }
}
