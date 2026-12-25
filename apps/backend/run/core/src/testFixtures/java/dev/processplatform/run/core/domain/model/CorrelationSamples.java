package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.RunCorrelationKey;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyType;
import dev.processplatform.process.graph.domain.model.RunKeyValue;

/**
 * Duas chaves de correlação de teste, com o que uma espera exige delas em cada
 * situação: a do pedido, tirada de {@code mensagem.numero}, e a da loja, de
 * {@code mensagem.loja}.
 */
public final class CorrelationSamples {

  public static final String ORDER_ID = "key-pedido";
  public static final String ORDER_NAME = "Pedido";
  public static final String ORDER_PROPERTY = "Número do pedido";
  public static final RunCorrelationKey ORDER = key(ORDER_ID, ORDER_NAME,
      "prop-numero", ORDER_PROPERTY, "mensagem.numero");
  public static final RunCorrelationKey STORE = key("key-loja", "Loja",
      "prop-loja", "Código da loja", "mensagem.loja");

  private CorrelationSamples() {
  }

  private static RunCorrelationKey key(String id, String name,
      String property, String propertyName, String messagePath) {
    return new RunCorrelationKey(id, name, List.of(new RunCorrelationKey.Part(
        property, propertyName, RunKeyType.ANY, messagePath)));
  }

  private static String propertyOf(RunCorrelationKey key) {
    return key.parts().getFirst().property();
  }

  /** A chave que ninguém preencheu: serve qualquer valor. */
  public static RunKeyCriterion open(RunCorrelationKey key) {
    return new RunKeyCriterion(key, Binding.OPEN, Map.of(), List.of());
  }

  /** A chave preenchida: só serve o mesmo valor. */
  public static RunKeyCriterion filled(RunCorrelationKey key, Object value) {
    return new RunKeyCriterion(key, Binding.FILLED,
        Map.of(propertyOf(key), value), List.of());
  }

  /** A chave calculada pelos dados do processo: só serve o mesmo valor. */
  public static RunKeyCriterion fromContext(RunCorrelationKey key,
      Object value) {
    return new RunKeyCriterion(key, Binding.CONTEXT,
        Map.of(propertyOf(key), value), List.of());
  }

  /** A chave que não pôde ser calculada: nenhum valor serve. */
  public static RunKeyCriterion withoutValue(RunCorrelationKey key) {
    return new RunKeyCriterion(key, Binding.WITHOUT_VALUE, Map.of(),
        List.of(key.parts().getFirst().name()));
  }

  /** O valor da chave na execução, que é a dona dele. */
  public static RunKeyValue value(RunCorrelationKey key, Object value) {
    return new RunKeyValue(RunKeyOwner.RUN, key.id(),
        Map.of(propertyOf(key), value), List.of());
  }
}
