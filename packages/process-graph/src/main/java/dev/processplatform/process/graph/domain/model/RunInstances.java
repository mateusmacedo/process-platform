package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * As instâncias que a origem da repetição manda abrir, calculadas uma vez, na
 * chegada da ficha: um valor por instância, ou o motivo de a origem não servir.
 */
final class RunInstances {

  static final String INCOMPLETE = "A repetição da etapa está incompleta no "
      + "desenho.";
  static final String NO_CANDIDATES = "A etapa se repete por candidato e não "
      + "tem nenhum candidato válido.";
  static final String NOT_A_COUNT = "A expressão precisa resultar em um "
      + "número inteiro de 0 a " + StepRepetition.MAX_INSTANCES + ".";
  static final String NOT_A_LIST = "A expressão precisa resultar em uma lista "
      + "de textos, de números ou de linhas de um grupo, sem posição vazia.";
  static final String TOO_MANY = "A lista passa de "
      + StepRepetition.MAX_INSTANCES + " itens, o máximo de uma repetição.";

  private RunInstances() {
  }

  static RunExpressions.Computed of(RunFlow flow, RunPlace place,
      StepRepetition form) {
    if (form == null) {
      return RunExpressions.Computed.failed(INCOMPLETE);
    }
    if (form.origin() == StepRepetition.Origin.CANDIDATES) {
      return perCandidate(place.step().candidates());
    }
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    return switch (flow.expressions().evaluate(form.expression(), scope)) {
      case Evaluated(Object value) -> read(form.origin(), value);
      case NotEvaluated(String problem) ->
        RunExpressions.Computed.failed(problem);
    };
  }

  /** As instâncias que o resultado da expressão da origem dá. */
  static RunExpressions.Computed read(StepRepetition.Origin origin,
      Object value) {
    return origin == StepRepetition.Origin.COUNT
        ? perNumber(value)
        : perItem(value);
  }

  private static RunExpressions.Computed perCandidate(
      StepCandidates candidates) {
    if (candidates == null || candidates.all().isEmpty()) {
      return RunExpressions.Computed.failed(NO_CANDIDATES);
    }
    return numbered(candidates.all().size());
  }

  private static RunExpressions.Computed perNumber(Object value) {
    if (!(value instanceof Number number) || !Numbers.isIntegerBetween(
        number.doubleValue(), 0, StepRepetition.MAX_INSTANCES)) {
      return RunExpressions.Computed.failed(NOT_A_COUNT);
    }
    return numbered(number.intValue());
  }

  private static RunExpressions.Computed numbered(int instances) {
    List<Object> numbers = new ArrayList<>();
    for (int index = 1; index <= instances; index++) {
      numbers.add((double) index);
    }
    return RunExpressions.Computed.of(List.copyOf(numbers));
  }

  private static RunExpressions.Computed perItem(Object value) {
    if (!(value instanceof List<?> written)) {
      return RunExpressions.Computed.failed(NOT_A_LIST);
    }
    if (written.size() > StepRepetition.MAX_INSTANCES) {
      return RunExpressions.Computed.failed(TOO_MANY);
    }
    List<Object> items = new ArrayList<>();
    for (Object one : written) {
      Object item = one instanceof Map<?, ?> row ? rowOf(row) : simple(one);
      if (item == null) {
        return RunExpressions.Computed.failed(NOT_A_LIST);
      }
      items.add(item);
    }
    return RunExpressions.Computed.of(List.copyOf(items));
  }

  /** A linha do grupo, ou {@code null} com um valor que não é simples. */
  private static Object rowOf(Map<?, ?> written) {
    Map<String, Object> row = new LinkedHashMap<>();
    for (Map.Entry<?, ?> cell : written.entrySet()) {
      Object value = cell.getValue() instanceof Boolean flag
          ? flag
          : simple(cell.getValue());
      if (value == null) {
        return null;
      }
      row.put(String.valueOf(cell.getKey()), value);
    }
    return row;
  }

  /** O texto ou o número, ou {@code null} quando o valor é outro. */
  private static Object simple(Object value) {
    if (value instanceof String) {
      return value;
    }
    boolean finite = value instanceof Number number
        && Double.isFinite(number.doubleValue());
    return finite ? ((Number) value).doubleValue() : null;
  }
}
