package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * O que uma etapa deixou na execução para as seguintes lerem
 * ({@code etapas.<chave>.<dado>}, ADR 0019).
 *
 * <p>
 * NOTE: {@code values} são os campos pela chave ou, no subprocesso, as
 * saídas declaradas, com {@link Double}, {@link Boolean} ou {@link String},
 * ou, no campo de lista, uma {@link java.util.List} de {@link Double} ou de
 * {@link String} (ADR 0041), ou, no de arquivo, a referência dele
 * ({@link FileReference}); o campo sem valor fica ausente. No "para cada",
 * cada campo é a lista dos valores dos itens, com {@code null} na posição do
 * item sem valor. {@code exit} é o nome da saída seguida,
 * {@code note} a observação de quem agiu (os dois podem faltar), e
 * {@code inputs} as entradas que o subprocesso recebeu ao começar.
 */
public record RunStepData(Map<String, Object> values, String exit,
    String note, Map<String, Object> inputs) {

  public RunStepData {
    values = ordered(values);
    inputs = ordered(inputs);
  }

  static RunStepData of(Map<String, Object> values, String exit,
      String note) {
    return new RunStepData(values, exit, note, Map.of());
  }

  /**
   * Os dados que uma expressão lê da etapa: os valores, com o nome no lugar
   * de cada arquivo, e, por último, a saída ({@code saida}) e a observação
   * ({@code parecer}).
   */
  Map<String, Object> offered() {
    Map<String, Object> offered = new LinkedHashMap<>();
    values.forEach(
        (key, value) -> offered.put(key, FileReference.asRead(value)));
    if (exit != null) {
      offered.put(DataKeys.EXIT, exit);
    }
    if (note != null) {
      offered.put(DataKeys.NOTE, note);
    }
    return Collections.unmodifiableMap(offered);
  }

  private static Map<String, Object> ordered(Map<String, Object> values) {
    Objects.requireNonNull(values, "values");
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
