package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O que uma espera exige de uma chave da mensagem: a chave, como tirá-la da
 * carga, e o valor que a instância já tem para ela. {@code failed} são os nomes
 * das propriedades sem valor na instância, só em {@link Binding#WITHOUT_VALUE}.
 *
 * <p>
 * NOTE: basta sozinho para o casamento ({@link MessageCorrelation}): quem
 * entrega a mensagem não precisa do desenho do processo que a espera.
 */
public record RunKeyCriterion(RunCorrelationKey key, Binding binding,
    Map<String, Object> values, List<String> failed) {

  /** Em que ponto está o valor da chave na instância. */
  public enum Binding {
    /** Ninguém a preencheu: aceita qualquer valor. */
    OPEN,
    /** Preenchida: só aceita o mesmo valor. */
    FILLED,
    /** O valor não pôde ser calculado: não aceita nenhum. */
    WITHOUT_VALUE
  }

  public RunKeyCriterion {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(binding, "binding");
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    failed = List.copyOf(failed);
  }

  /**
   * O critério da chave com o valor da instância, que pode faltar.
   *
   * <p>
   * WHY: o valor que não tem as mesmas propriedades da chave é o de outra
   * versão do processo, levado por uma migração; tratá-lo como livre receberia
   * a mensagem de outra instância.
   */
  static RunKeyCriterion of(RunCorrelationKey key, RunKeyValue value) {
    if (value == null) {
      return new RunKeyCriterion(key, Binding.OPEN, Map.of(), List.of());
    }
    List<String> properties = key.parts().stream()
        .map(RunCorrelationKey.Part::property).toList();
    boolean usable = value.values().size() == properties.size()
        && value.values().keySet().containsAll(properties);
    if (usable) {
      return new RunKeyCriterion(key, Binding.FILLED, value.values(),
          List.of());
    }
    return new RunKeyCriterion(key, Binding.WITHOUT_VALUE, Map.of(),
        value.failed().isEmpty() ? namesOf(key) : value.failed());
  }

  private static List<String> namesOf(RunCorrelationKey key) {
    return key.parts().stream().map(RunCorrelationKey.Part::name).toList();
  }
}
