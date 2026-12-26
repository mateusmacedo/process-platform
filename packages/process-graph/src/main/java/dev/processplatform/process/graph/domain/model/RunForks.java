package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * As etapas de que a ficha sai por todas as saídas de uma vez: a abertura
 * paralela, por uma porta por ramo; o Início e a decisão por evento, por cada
 * ligação da porta única (BPMN 10.4.2 e 13.3.4).
 */
final class RunForks {

  private RunForks() {
  }

  static boolean leavesByEveryExit(RunStep step) {
    return step.kind() == NodeKind.PARALLEL_SPLIT
        || step.node().type().leavesByEveryLink();
  }

  /** A etapa deixa mais de uma ficha no nível, até a junção que as reúne. */
  static boolean opensBranches(RunStep step) {
    return switch (step.kind()) {
      case PARALLEL_SPLIT, FOR_EACH -> true;
      case START -> step.exits().size() > 1;
      default -> false;
    };
  }

  /**
   * Uma saída por ligação da porta única, na ordem do desenho; sem ligação, uma
   * só, sem destino, em que o caminho termina.
   *
   * <p>
   * NOTE: as saídas têm o mesmo id, o da porta: a ficha passa por todas juntas,
   * e nenhuma é escolhida.
   */
  static List<RunStep.Exit> linksOf(Graph graph, Node node) {
    List<RunStep.Exit> exits = new ArrayList<>();
    for (Edge edge : graph.edgesOutOf(node.id())) {
      if (Ports.SINGLE_OUTPUT.equals(edge.outputPort())) {
        exits.add(exitTo(graph.node(edge.target())
            .filter(RunCompiler::isStep).map(Node::id).orElse(null)));
      }
    }
    return exits.isEmpty() ? List.of(exitTo(null)) : exits;
  }

  private static RunStep.Exit exitTo(String target) {
    return new RunStep.Exit(Ports.SINGLE_OUTPUT, PortMeaning.NEXT, null, null,
        target);
  }
}
