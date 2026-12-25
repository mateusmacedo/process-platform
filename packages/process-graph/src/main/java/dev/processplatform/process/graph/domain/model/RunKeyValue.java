package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O valor de uma chave de correlação na instância, com o dono dele:
 * {@code values} traz o de cada propriedade, pelo id dela.
 *
 * <p>
 * NOTE: a chave que ninguém preencheu não tem registro nenhum e aceita qualquer
 * valor. A que não pôde ser calculada, da mensagem ou dos dados do processo,
 * tem registro sem valor, com os nomes das propriedades em {@code failed}, e
 * não aceita nenhum.
 */
public record RunKeyValue(RunKeyOwner owner, String key,
    Map<String, Object> values, List<String> failed) {

  public RunKeyValue {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(key, "key");
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    failed = List.copyOf(failed);
  }

  static RunKeyValue filled(RunKeyOwner owner, String key,
      Map<String, Object> values) {
    return new RunKeyValue(owner, key, values, List.of());
  }

  static RunKeyValue withoutValue(RunKeyOwner owner, String key,
      List<String> failed) {
    return new RunKeyValue(owner, key, Map.of(), failed);
  }

  boolean isOf(RunKeyOwner other, String otherKey) {
    return owner.equals(other) && key.equals(otherKey);
  }
}
