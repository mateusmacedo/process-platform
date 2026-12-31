package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;

/** A decisão tem um só ramo padrão, mesmo quando a proposta repete o mesmo. */
class ProposalRepeatedDefaultBranchTest {

  @Test
  void acceptsTheDefaultBranchSetOnce() {
    assertNull(describe(decisionWithDefault()).refusal());
  }

  @Test
  void refusesTheDefaultBranchSetTwiceForTheSameDecision() {
    ProposalJson repeated = decisionWithDefault().operation("setDefaultBranch",
        "nodeId", "n3", "branchId", "b2");

    assertEquals(SuggestionFailure.OUT_OF_CONTRACT,
        describe(repeated).refusal());
  }

  @Test
  void refusesADefaultBranchThatAlsoHasACondition() {
    ProposalJson bothWays = automaticDecision()
        .operation("setBranchComparison", "nodeId", "n3", "branchId", "b2",
            "dataNodeId", "n2", "dataKey", "valor", "operator", "<", "value",
            "10")
        .operation("setDefaultBranch", "nodeId", "n3", "branchId", "b2");

    assertEquals(SuggestionFailure.OUT_OF_CONTRACT,
        describe(bothWays).refusal());
  }

  private static ProposalJson decisionWithDefault() {
    return automaticDecision().operation("setDefaultBranch", "nodeId", "n3",
        "branchId", "b2");
  }

  private static ProposalJson automaticDecision() {
    return new ProposalJson()
        .operation("addStep", "id", "n1", "kind", "start", "label", "Início")
        .operation("addStep", "id", "n2", "kind", "human-task", "label",
            "Informar pedido")
        .operation("addField", "id", "f1", "nodeId", "n2", "label", "Valor",
            "fieldType", "number", "key", "valor", "required", true)
        .operation("addStep", "id", "n3", "kind", "decision", "label",
            "Valor alto?")
        .operation("addBranch", "id", "b1", "nodeId", "n3", "label",
            "Valor alto")
        .operation("addBranch", "id", "b2", "nodeId", "n3", "label", "Demais")
        .operation("addStep", "id", "n4", "kind", "end", "label", "Fim")
        .operation("addStep", "id", "n5", "kind", "end", "label", "Recusado")
        .operation("connect", "nodeId", "n1", "port", "out", "targetId", "n2")
        .operation("connect", "nodeId", "n2", "port", "out", "targetId", "n3")
        .operation("connect", "nodeId", "n3", "port", "b1", "targetId", "n4")
        .operation("connect", "nodeId", "n3", "port", "b2", "targetId", "n5")
        .operation("setBranchComparison", "nodeId", "n3", "branchId", "b1",
            "dataNodeId", "n2", "dataKey", "valor", "operator", ">", "value",
            "1000");
  }

  private static ProposalVerdict describe(ProposalJson proposal) {
    SuggestionIntent intent = SuggestionIntent.DESCRIBE_PROCESS;
    SuggestionSelection nothing = SuggestionSelection.nothing();
    Graph shared = SharedDesign.of(intent, nothing, Graph.empty());
    return new ProposalReview(intent, nothing, shared).of(proposal.build());
  }
}
