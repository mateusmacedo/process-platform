package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Uma chave de correlação que a execução calcula pelos dados do processo: o id
 * e o nome da chave e, para cada campo dela, a expressão sobre os dados das
 * etapas.
 */
public record RunKeySubscription(String key, String name,
    List<Source> sources) {

  public RunKeySubscription {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(name, "name");
    sources = List.copyOf(sources);
  }

  /** De onde vem um campo da chave: a propriedade, o tipo e a expressão. */
  public record Source(String property, String name, RunKeyType type,
      String dataPath) {

    public Source {
      Objects.requireNonNull(property, "property");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(dataPath, "dataPath");
    }
  }
}
