package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.DataObjects;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Onde a execução para à espera de uma pessoa, de um prazo ou de um evento de
 * fora (ADR 0041). O bloco de decisão espera quando quem escolhe é uma pessoa,
 * e o subprocesso desenhado no bloco, quando nenhum caminho dele chega ao fim
 * sem esperar.
 *
 * <p>
 * NOTE: o que a plataforma faz sozinha (atividade automática, "para cada") não
 * conta como espera, nem o subprocesso que chama outro processo, porque o que
 * ele executa não está neste desenho.
 */
final class WaitingSteps {

  private static final Set<NodeKind> ALWAYS = Set.of(NodeKind.TASK,
      NodeKind.HUMAN_TASK, NodeKind.APPROVAL, NodeKind.WAIT_EVENT,
      NodeKind.RECEIVE_TASK, NodeKind.TIMER);
  private static final Set<NodeKind> CHOICES = Set.of(NodeKind.DECISION,
      NodeKind.INCLUSIVE_SPLIT);

  private WaitingSteps() {
  }

  static boolean waits(Node node) {
    if (ALWAYS.contains(node.kind())) {
      return true;
    }
    if (CHOICES.contains(node.kind())) {
      return !Boolean.TRUE.equals(node.data().flag(NodeField.AUTOMATIC));
    }
    return node.data().process() != null
        && !endsWithoutWaiting(node.data().process());
  }

  private static boolean endsWithoutWaiting(Graph drawn) {
    Graph inner = DataObjects.flowOf(drawn);
    List<String> starts = new ArrayList<>();
    Map<String, List<String>> next = GraphPaths.next(inner);
    for (Node node : inner.nodes()) {
      if (node.kind() == NodeKind.START) {
        starts.add(node.id());
      }
      if (waits(node)) {
        next.remove(node.id());
      }
    }
    for (String reached : GraphPaths.walk(starts, next)) {
      if (next.containsKey(reached) && next.get(reached).isEmpty()) {
        return true;
      }
    }
    return false;
  }
}
