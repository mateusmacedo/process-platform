package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * O caminho da borda que não interrompe corre ao lado do fluxo da atividade.
 *
 * <p>
 * WHY: a atividade continua, e o caminho que volta ao fluxo principal faz o que
 * vem depois do encontro executar mais de uma vez; o BPMN recomenda terminá-lo
 * num Fim próprio (10.4.6). É um aviso, porque repetir pode ser o que o desenho
 * quer.
 */
final class BoundaryPathRule {

  private BoundaryPathRule() {
  }

  static List<ValidationIssue> of(Graph level, Node boundary) {
    boolean attached = boundary.parentId() != null
        && level.node(boundary.parentId()).isPresent();
    if (BoundaryRules.interrupts(boundary) || !attached) {
      return List.of();
    }
    return meeting(level, boundary)
        .map(node -> List.of(EventRules.nodeIssue(
            "boundary-path-rejoins", boundary,
            "o caminho deste evento volta ao fluxo principal em \""
                + node.name() + "\" sem interromper a atividade, e o que vem "
                + "depois pode executar mais de uma vez; termine o caminho num "
                + "Fim próprio",
            NodeField.INTERRUPTING).warning()))
        .orElse(List.of());
  }

  /** O primeiro nó do desenho em que o caminho encontra o da atividade. */
  private static Optional<Node> meeting(Graph level, Node boundary) {
    Map<String, List<String>> next = GraphPaths.next(level);
    Set<String> aside = GraphPaths.walk(
        next.getOrDefault(boundary.id(), List.of()), next);
    Set<String> main = GraphPaths.walk(List.of(boundary.parentId()),
        withoutParallelPaths(level, next));
    return level.nodes().stream()
        .filter(node -> aside.contains(node.id()) && main.contains(node.id()))
        .findFirst();
  }

  /** O fluxo sem os desvios das bordas que não interrompem. */
  private static Map<String, List<String>> withoutParallelPaths(Graph level,
      Map<String, List<String>> next) {
    for (Node node : level.nodes()) {
      List<String> targets = next.get(node.parentId());
      boolean aside = node.kind() == NodeKind.EXCEPTION && targets != null
          && !BoundaryRules.interrupts(node);
      if (aside) {
        List<String> kept = new ArrayList<>(targets);
        kept.remove(node.id());
        next.put(node.parentId(), kept);
      }
    }
    return next;
  }
}
