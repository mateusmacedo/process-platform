package dev.processplatform.process.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.model.ServiceContract;

/** O que a leitura de um arquivo de contrato devolve; nada é gravado. */
public sealed interface ContractReading
    permits
    ContractIndex,
    ContractProposal {

  /** De onde o contrato veio: o formato, o título e a versão do arquivo. */
  ServiceContract.Source source();

  List<ContractNotice> notices();
}
