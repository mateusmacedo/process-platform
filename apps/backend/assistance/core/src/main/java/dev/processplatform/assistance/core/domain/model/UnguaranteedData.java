package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;

/**
 * O dado que a condição de um ramo lê de um bloco que pode não ter rodado no
 * caminho até a decisão. Sem o dado, a escolha fica com uma pessoa.
 *
 * @param nodeId
 *          a decisão
 * @param branchId
 *          o ramo com a condição
 * @param dataNodeId
 *          o bloco que deixa o dado
 * @param dataKey
 *          a chave do dado
 */
public record UnguaranteedData(String nodeId, String branchId,
    String dataNodeId, String dataKey) {

  static List<UnguaranteedData> of(Proposal proposal, Graph after) {
    List<UnguaranteedData> unguaranteed = new ArrayList<>();
    for (ProposedOperation operation : proposal.operations()) {
      if (operation.type() == OperationType.SET_BRANCH_COMPARISON
          && !GraphPaths.alwaysBefore(after, operation.nodeId())
              .contains(operation.dataNodeId())) {
        unguaranteed.add(new UnguaranteedData(operation.nodeId(),
            operation.branchId(), operation.dataNodeId(),
            operation.dataKey()));
      }
    }
    return unguaranteed;
  }
}
