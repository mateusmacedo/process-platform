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
import dev.processplatform.process.graph.domain.model.HttpBinding;

/**
 * As operações de um contrato lido: a lista para a pessoa escolher e a proposta
 * com as escolhidas. É igual para todo formato.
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

  private ContractOperation listed(ServiceOperation operation) {
    String refusal = OperationConversion
        .refusalOf(operation, described.document()).orElse(null);
    return new ContractOperation(operation.sourceKey(), operation.name(),
        HttpBinding.TRANSPORT, operation.method() + " " + operation.path(),
        refusal);
  }

  ContractProposal propose(Set<String> sourceKeys) {
    List<ServiceOperation> chosen = described.operations().stream()
        .filter(operation -> sourceKeys.contains(operation.sourceKey()))
        .toList();
    if (chosen.isEmpty() || chosen.size() != sourceKeys.size()) {
      throw invalid("Uma das operações escolhidas não está no arquivo. Leia o"
          + " arquivo de novo.");
    }
    ContractDeclarations declarations = new ContractDeclarations();
    List<ContractNotice> notices = new ArrayList<>(described.notices());
    for (ServiceOperation operation : chosen) {
      OperationConversion.Converted converted = converted(operation);
      declarations.add(operation, converted);
      notices.addAll(converted.notices());
    }
    return new ContractProposal(described.source(),
        declarations.ofContract(described.source()), notices,
        new ContractProposal.Counts(described.operations().size(),
            chosen.size(), described.externalReferences()));
  }

  private OperationConversion.Converted converted(ServiceOperation operation) {
    try {
      return OperationConversion.convert(operation, described.document());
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
