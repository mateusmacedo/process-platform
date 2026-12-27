package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;

/**
 * As operações de um contrato lido: a lista para a pessoa escolher e a proposta
 * com as escolhidas. É igual em qualquer formato.
 */
final class OperationSelection {

  private final ServiceDescription described;

  OperationSelection(ServiceDescription described) {
    this.described = described;
  }

  ContractIndex list() {
    List<ContractOperation> operations = described.operations().stream()
        .map(this::listed).toList();
    return new ContractIndex(described.source(), operations,
        described.notices());
  }

  private ContractOperation listed(DescribedOperation operation) {
    return new ContractOperation(operation.sourceKey(), operation.name(),
        operation.transport(), operation.summary(),
        operation.refusalIn(described.document()).orElse(null));
  }

  ContractProposal propose(Set<String> sourceKeys) {
    List<? extends DescribedOperation> chosen = described.operations()
        .stream()
        .filter(operation -> sourceKeys.contains(operation.sourceKey()))
        .toList();
    if (chosen.isEmpty() || chosen.size() != sourceKeys.size()) {
      throw invalid("Uma das operações escolhidas não está no arquivo. Leia o"
          + " arquivo de novo.");
    }
    ContractDeclarations declarations = new ContractDeclarations();
    List<ContractNotice> notices = new ArrayList<>(described.notices());
    for (DescribedOperation operation : chosen) {
      ProposedCall call = callOf(operation);
      declarations.add(operation, call);
      notices.addAll(call.notices());
    }
    return new ContractProposal(described.source(),
        declarations.ofContract(described.source()), notices,
        new ContractProposal.Counts(described.operations().size(),
            chosen.size(), described.externalReferences()));
  }

  private ProposedCall callOf(DescribedOperation operation) {
    try {
      return operation.callIn(described.document());
    } catch (OperationRefused refused) {
      throw invalid("A operação " + quoted(operation.name())
          + " não pode ser importada. " + refused.getMessage());
    }
  }

  private static InvalidContract invalid(String message) {
    return new InvalidContract(InvalidContract.Code.SELECTION_INVALID,
        message);
  }
}
