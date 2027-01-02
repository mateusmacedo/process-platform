package dev.processplatform.assistance.core.domain.model;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** O dado que sai do desenho com um bloco removido. */
final class LostData {

  private LostData() {
  }

  /**
   * Recusa a proposta que tira um bloco e deixa uma condição lendo o dado dele.
   */
  static void requireNone(Proposal proposal, Graph before, Graph after) {
    for (String lost : keysOnlyIn(before, after)) {
      Pattern reading = Pattern.compile(
          "\\b" + ExpressionEngine.STEPS_ROOT + "\\." + lost + "\\b");
      for (Node node : after.nodes()) {
        requireNotRead(proposal, node, reading);
      }
    }
  }

  private static void requireNotRead(Proposal proposal, Node node,
      Pattern reading) {
    for (Branch branch : node.data().branches()) {
      if (branch.condition() != null
          && reading.matcher(branch.condition()).find()
          && !proposal.compares(node.id(), branch.id())) {
        throw new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
      }
    }
  }

  private static Set<String> keysOnlyIn(Graph before, Graph after) {
    Set<String> keys = new HashSet<>();
    OfferedStep.of(before).forEach(step -> keys.add(step.key()));
    OfferedStep.of(after).forEach(step -> keys.remove(step.key()));
    return keys;
  }
}
