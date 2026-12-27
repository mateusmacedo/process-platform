package dev.processplatform.process.adapters.out.contract;

import java.util.List;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ServiceBinding;

/**
 * Uma operação pronta para virar definição do processo: os campos, os erros e
 * o vínculo com o transporte dela.
 */
interface ProposedCall {

  /**
   * Um erro que o serviço declara. {@code key} o distingue dos outros da mesma
   * operação, e {@code fields} fica vazio no que não descreve campos.
   */
  record DeclaredError(String key, String code, String reason,
      List<ItemField> fields) {

    public DeclaredError {
      fields = List.copyOf(fields);
    }
  }

  List<ItemField> input();

  /** Vazia na operação que não responde ou cuja resposta não tem campos. */
  List<ItemField> output();

  List<DeclaredError> errors();

  List<ContractNotice> notices();

  /** O vínculo; {@code errorRefs} segue a ordem de {@link #errors()}. */
  ServiceBinding.Transport transport(List<String> errorRefs);
}
