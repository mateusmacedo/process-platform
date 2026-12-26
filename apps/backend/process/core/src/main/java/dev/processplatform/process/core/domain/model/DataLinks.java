package dev.processplatform.process.core.domain.model;

import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.DataObjects;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeCategory;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;

/**
 * As ligações dos objetos de dados: a que sai do objeto diz que a etapa o lê,
 * e a que chega nele, que ela o grava. Toda atividade faz os dois; o evento
 * que captura só grava, e o que lança só lê, como no BPMN.
 */
final class DataLinks {

  /** O que a etapa faz com o dado. */
  private enum Use {
    READ,
    WRITE
  }

  private static final Set<Use> NONE = EnumSet.noneOf(Use.class);
  private static final Set<Use> READ_AND_WRITE = EnumSet.allOf(Use.class);
  private static final Set<Use> READ_ONLY = EnumSet.of(Use.READ);
  private static final Set<Use> WRITE_ONLY = EnumSet.of(Use.WRITE);

  private static final Map<NodeKind, Set<Use>> OF_EVENTS = Map.of(
      NodeKind.START, WRITE_ONLY, NodeKind.WAIT_EVENT, WRITE_ONLY,
      NodeKind.TIMER, WRITE_ONLY, NodeKind.EXCEPTION, WRITE_ONLY,
      NodeKind.THROW_EVENT, READ_ONLY, NodeKind.END, READ_ONLY);

  private DataLinks() {
  }

  /** O problema da ligação de dados; vazio quando ela serve. */
  static Optional<ConnectionProblem> problem(Graph graph, Edge edge,
      Node source, Node target) {
    boolean reads = DataObjects.isObject(source);
    Use use = reads ? Use.READ : Use.WRITE;
    Node step = reads ? target : source;
    Set<Use> accepted = usesOf(step);
    if (accepted.isEmpty()) {
      return Optional.of(ConnectionProblem.DATA_END);
    }
    if (!accepted.contains(use)) {
      return Optional.of(reads
          ? ConnectionProblem.DATA_WRITE_ONLY
          : ConnectionProblem.DATA_READ_ONLY);
    }
    if (!reads && !Ports.outputIdsOf(step).contains(edge.outputPort())) {
      return Optional.of(ConnectionProblem.UNKNOWN_OUTPUT);
    }
    if (!Ports.INPUT.equals(edge.inputPort())) {
      return Optional.of(ConnectionProblem.UNKNOWN_INPUT);
    }
    return isRepeated(graph, edge)
        ? Optional.of(ConnectionProblem.DUPLICATE)
        : Optional.empty();
  }

  private static Set<Use> usesOf(Node step) {
    return step.type().category() == NodeCategory.ACTIVITIES
        ? READ_AND_WRITE
        : OF_EVENTS.getOrDefault(step.kind(), NONE);
  }

  private static boolean isRepeated(Graph graph, Edge edge) {
    for (Edge other : graph.edges()) {
      if (!other.id().equals(edge.id())
          && other.source().equals(edge.source())
          && other.target().equals(edge.target())) {
        return true;
      }
    }
    return false;
  }
}
