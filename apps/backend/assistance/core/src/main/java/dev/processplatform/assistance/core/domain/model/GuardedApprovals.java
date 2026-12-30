package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * As aprovações do desenho e o que só se alcança passando por cada uma.
 *
 * <p>
 * WHY: nenhuma operação diz que remove ou contorna uma aprovação. Por isso a
 * conferência compara os caminhos de antes e de depois, em vez de olhar a
 * operação (ADR 0065). A que deixa de ser alcançada recusa a proposta; a
 * contornada vira um aviso, porque o atalho pode ser o que a pessoa pediu.
 *
 * <p>
 * NOTE: uma condição que nunca escolhe o ramo da aprovação não é percebida
 * aqui, porque o caminho continua desenhado. Quem mostra isso é a simulação.
 */
final class GuardedApprovals {

  private final Graph before;
  private final Graph after;

  private GuardedApprovals(Graph before, Graph after) {
    this.before = before;
    this.after = after;
  }

  /**
   * As aprovações que ganham um contorno, na ordem do desenho; recusa a
   * proposta que tira uma aprovação do caminho.
   */
  static List<String> bypassed(Graph before, Graph after) {
    GuardedApprovals approvals = new GuardedApprovals(before, after);
    Set<String> reachedBefore = reached(before, null);
    Set<String> reachedAfter = reached(after, null);
    List<String> bypassed = new ArrayList<>();
    for (Node node : before.nodes()) {
      if (node.kind() != NodeKind.APPROVAL
          || !reachedBefore.contains(node.id())) {
        continue;
      }
      if (!reachedAfter.contains(node.id())) {
        throw new RefusedProposal(SuggestionFailure.APPROVAL_REMOVED);
      }
      if (approvals.isBypassed(node.id(), reachedBefore)) {
        bypassed.add(node.id());
      }
    }
    return bypassed;
  }

  private boolean isBypassed(String approvalId, Set<String> reachedBefore) {
    Set<String> aroundBefore = reached(before, approvalId);
    Set<String> aroundAfter = reached(after, approvalId);
    for (String nodeId : reachedBefore) {
      if (!aroundBefore.contains(nodeId) && aroundAfter.contains(nodeId)) {
        return true;
      }
    }
    return false;
  }

  /** O que o fluxo alcança desde o início, sem passar de {@code stopAt}. */
  private static Set<String> reached(Graph design, String stopAt) {
    List<String> starts = new ArrayList<>();
    for (Node node : design.nodes()) {
      if (node.kind() == NodeKind.START) {
        starts.add(node.id());
      }
    }
    Map<String, List<String>> next = GraphPaths.next(design);
    return GraphPaths.walk(starts, next, stopAt);
  }
}
