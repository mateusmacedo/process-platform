package dev.processplatform.run.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.FileReference;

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
 * ordem em que as etapas os deixaram; {@code progress} guarda, pelo
 * endereço, o andamento de cada etapa que repete com contagem em curso (no
 * Laço, as passagens contadas e o máximo, ADR 0041).
 */
public record StepStates(Map<String, State> states, List<String> takenExits,
    Map<String, StepData> data, Map<String, Progress> progress) {

  private static final String STEP = "a etapa";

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
   * NOTE: cada valor é texto, número ou verdadeiro e falso, ou, no campo de
   * lista, a lista dos itens, textos ou números, ou, no grupo, a lista das
   * linhas, cada uma com texto, número ou verdadeiro e falso pela chave do
   * subcampo (ADR 0041), ou, no campo de arquivo, a referência dele
   * (ADR 0053), como o interpretador o guarda; o campo sem valor fica fora de
   * {@code values}.
   * No resultado de um "para cada", cada campo é a lista dos valores dos
   * itens, que pode ter verdadeiro e falso, referências de arquivo e
   * {@code null} na posição do item sem valor.
   * {@code uncheckedFields} são as chaves dos campos que passaram sem a
   * conferência da API (ADR 0054).
   */
  public record StepData(Map<String, Object> values, Optional<String> exit,
      Optional<String> note, Map<String, Object> inputs,
      List<String> uncheckedFields) {

    /** O dado sem campo que passou sem conferência. */
    public StepData(Map<String, Object> values, Optional<String> exit,
        Optional<String> note, Map<String, Object> inputs) {
      this(values, exit, note, inputs, List.of());
    }

    public StepData {
      uncheckedFields = List.copyOf(uncheckedFields);
      values = checked(values, "values");
      Objects.requireNonNull(exit, "exit");
      Objects.requireNonNull(note, "note");
      inputs = checked(inputs, "inputs");
    }

    private static Map<String, Object> checked(Map<String, Object> values,
        String name) {
      Objects.requireNonNull(values, name);
      Map<String, Object> copy = new LinkedHashMap<>();
      for (Map.Entry<String, Object> entry : values.entrySet()) {
        Texts.require(entry.getKey(), "a chave do dado");
        copy.put(entry.getKey(), copyOf(entry.getKey(), entry.getValue()));
      }
      return Collections.unmodifiableMap(copy);
    }

    private static Object copyOf(String key, Object value) {
      if (isItem(value)) {
        return copyOfItem(value);
      }
      if (value instanceof List<?> items && isListValue(items)) {
        List<Object> copy = new ArrayList<>();
        items.forEach(item -> copy.add(copyOfItem(item)));
        return Collections.unmodifiableList(copy);
      }
      if (value instanceof List<?> rows && isGroupValue(rows)) {
        return copyOfRows(rows);
      }
      throw new IllegalArgumentException("o dado não é texto, número,"
          + " verdadeiro e falso, arquivo, lista desses valores nem linhas"
          + " deles: " + key);
    }

    private static Object copyOfItem(Object value) {
      Optional<FileReference> file = FileReference.of(value);
      return file.isPresent() ? file.get().toValue() : value;
    }

    private static List<Object> copyOfRows(List<?> rows) {
      List<Object> copy = new ArrayList<>();
      for (Object row : rows) {
        copy.add(Collections
            .unmodifiableMap(new LinkedHashMap<>((Map<?, ?>) row)));
      }
      return Collections.unmodifiableList(copy);
    }

    private static boolean isListValue(List<?> items) {
      for (Object item : items) {
        if (item != null && !isItem(item)) {
          return false;
        }
      }
      return true;
    }

    private static boolean isGroupValue(List<?> rows) {
      for (Object row : rows) {
        if (!(row instanceof Map<?, ?> cells) || !isRow(cells)) {
          return false;
        }
      }
      return true;
    }

    private static boolean isRow(Map<?, ?> cells) {
      for (Map.Entry<?, ?> cell : cells.entrySet()) {
        boolean named = cell.getKey() instanceof String key && !key.isBlank();
        if (!named || !isScalar(cell.getValue())) {
          return false;
        }
      }
      return true;
    }

    private static boolean isItem(Object value) {
      return isScalar(value) || FileReference.of(value).isPresent();
    }

    private static boolean isScalar(Object value) {
      return value instanceof String || value instanceof Number
          || value instanceof Boolean;
    }
  }

  /** O andamento de uma etapa que repete: o feito e o total. */
  public record Progress(int done, int total) {

    public Progress {
      if (done < 0 || total < 0) {
        throw new IllegalArgumentException(
            "o andamento não tem número negativo");
      }
    }
  }

  public StepStates {
    Objects.requireNonNull(states, "states");
    for (Map.Entry<String, State> entry : states.entrySet()) {
      Texts.require(entry.getKey(), STEP);
      Objects.requireNonNull(entry.getValue(), "state");
    }
    states = Collections.unmodifiableMap(new LinkedHashMap<>(states));
    takenExits = List.copyOf(takenExits);
    Objects.requireNonNull(data, "data");
    for (Map.Entry<String, StepData> entry : data.entrySet()) {
      Texts.require(entry.getKey(), STEP);
      Objects.requireNonNull(entry.getValue(), "data");
    }
    data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    Objects.requireNonNull(progress, "progress");
    for (Map.Entry<String, Progress> entry : progress.entrySet()) {
      Texts.require(entry.getKey(), STEP);
      Objects.requireNonNull(entry.getValue(), "progress");
    }
    progress = Collections.unmodifiableMap(new LinkedHashMap<>(progress));
  }

  /** O estado sem nenhuma etapa que repete em curso. */
  public StepStates(Map<String, State> states, List<String> takenExits,
      Map<String, StepData> data) {
    this(states, takenExits, data, Map.of());
  }

  /**
   * As marcas de uma execução encerrada: as etapas resolvidas, as saídas
   * percorridas e os dados ficam, e nenhuma etapa segue em curso nem em
   * espera, nem com andamento.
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
