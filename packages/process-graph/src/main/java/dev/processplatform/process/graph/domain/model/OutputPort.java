package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Uma porta de saída de um nó, com o nome que a tela mostra; a saída única de
 * uma atividade não tem nome ({@code label} é {@code null}).
 */
public record OutputPort(String id, PortMeaning meaning, String label) {

  public OutputPort {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(meaning, "meaning");
  }
}
