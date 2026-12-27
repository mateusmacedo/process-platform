package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.port.out.ServiceContracts;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/** Guarda o que foi pedido à leitura e responde sempre o mesmo. */
final class FakeContracts implements ServiceContracts {

  private static final ServiceContract.Source SOURCE = new ServiceContract.Source(
      "openapi", "Estoque", "1.0");

  static final ContractIndex INDEX = new ContractIndex(SOURCE, List.of(),
      List.of());
  static final ContractProposal PROPOSAL = new ContractProposal(SOURCE,
      Declarations.empty(), List.of(),
      new ContractProposal.Counts(1, 1, 0));

  final List<ContractFile> listed = new ArrayList<>();
  final List<Set<String>> proposed = new ArrayList<>();

  @Override
  public ContractIndex list(ContractFile file) {
    listed.add(file);
    return INDEX;
  }

  @Override
  public ContractProposal propose(ContractFile file, Set<String> sourceKeys) {
    proposed.add(sourceKeys);
    return PROPOSAL;
  }
}
