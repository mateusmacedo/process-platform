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
    WITHOUT_VALUE,
    /**
     * Calculada pelos dados do processo: só aceita o mesmo valor, e a mesma
     * mensagem serve a toda espera em que ela casa.
     */
    CONTEXT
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
    return value == null
        ? new RunKeyCriterion(key, Binding.OPEN, Map.of(), List.of())
        : known(key, value, Binding.FILLED);
  }

  /**
   * O critério da chave que o processo calcula pelos dados dele, que sem valor
   * não fica livre.
   */
  static RunKeyCriterion ofContext(RunCorrelationKey key, RunKeyValue value) {
    return value == null
        ? withoutValue(key, List.of())
        : known(key, value, Binding.CONTEXT);
  }

  private static RunKeyCriterion known(RunCorrelationKey key,
      RunKeyValue value, Binding filled) {
    List<String> properties = key.parts().stream()
        .map(RunCorrelationKey.Part::property).toList();
    boolean usable = value.values().size() == properties.size()
        && value.values().keySet().containsAll(properties);
    return usable
        ? new RunKeyCriterion(key, filled, value.values(), List.of())
        : withoutValue(key, value.failed());
  }

  private static RunKeyCriterion withoutValue(RunCorrelationKey key,
      List<String> failed) {
    return new RunKeyCriterion(key, Binding.WITHOUT_VALUE, Map.of(),
        failed.isEmpty() ? namesOf(key) : failed);
  }

  /** A instância já tem o valor da chave, de uma mensagem ou dos dados. */
  boolean hasValue() {
    return binding == Binding.FILLED || binding == Binding.CONTEXT;
  }

  private static List<String> namesOf(RunCorrelationKey key) {
    return key.parts().stream().map(RunCorrelationKey.Part::name).toList();
  }
}
