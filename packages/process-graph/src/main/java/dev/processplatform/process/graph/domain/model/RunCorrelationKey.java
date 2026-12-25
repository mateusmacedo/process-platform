package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Uma chave de correlação como uma mensagem a leva: o id e o nome da chave e,
 * para cada campo dela, a expressão que tira o valor da carga dessa mensagem.
 */
public record RunCorrelationKey(String id, String name, List<Part> parts) {

  public RunCorrelationKey {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    parts = List.copyOf(parts);
  }

  /** Um campo da chave: a propriedade, o tipo e a expressão de extração. */
  public record Part(String property, String name, RunKeyType type,
      String messagePath) {

    public Part {
      Objects.requireNonNull(property, "property");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(messagePath, "messagePath");
    }
  }
}
