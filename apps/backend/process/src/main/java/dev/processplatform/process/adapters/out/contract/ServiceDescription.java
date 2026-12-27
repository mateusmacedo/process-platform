package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * O que um arquivo de contrato descreve, igual em qualquer formato.
 * {@code document} é a árvore em que as referências dos esquemas se resolvem.
 */
record ServiceDescription(ServiceContract.Source source, JsonNode document,
    List<? extends DescribedOperation> operations, int externalReferences,
    List<ContractNotice> notices) {

  ServiceDescription {
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(document, "document");
    operations = List.copyOf(operations);
    notices = List.copyOf(notices);
  }
}
