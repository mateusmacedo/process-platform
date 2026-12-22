package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A entrada da atividade de uma etapa, calculada pelas expressões do bloco
 * (ADR 0044): os valores, pelo nome do campo da entrada, e os problemas do
 * que não se calcula, cada um com o nome do campo e o motivo; sem problemas,
 * a entrada está pronta para a atividade.
 */
public record ActivityInput(Map<String, Object> values,
    List<String> problems) {

  /** A entrada sem campo nenhum, do endereço que não leva a um bloco. */
  public static final ActivityInput EMPTY = new ActivityInput(Map.of(),
      List.of());

  public ActivityInput {
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    problems = List.copyOf(problems);
  }
}
