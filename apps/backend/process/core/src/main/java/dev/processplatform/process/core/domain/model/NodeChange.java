package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Node;

/**
 * Um nó acrescentado, removido ou alterado entre duas revisões.
 *
 * <p>
 * NOTE: {@code name} é o nome do nó na revisão mais nova, ou na antiga quando
 * ele saiu; {@code fields} diz, em PT-BR e sem repetição, o que mudou no nó
 * alterado, e fica vazio nos outros casos.
 */
public record NodeChange(String nodeId, String name, String kindLabel,
    RevisionChange change, List<String> fields) {

  public NodeChange {
    Objects.requireNonNull(nodeId, "nodeId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(kindLabel, "kindLabel");
    Objects.requireNonNull(change, "change");
    fields = List.copyOf(fields);
  }

  static NodeChange of(Node node, RevisionChange change,
      List<String> fields) {
    return new NodeChange(node.id(), node.name(), node.kind().label(), change,
        fields);
  }
}
