package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * A chamada SOAP com as estruturas convertidas. {@code binding} traz as partes
 * de todos os elementos lidos e ainda não tem os erros.
 */
record SoapCall(SoapBinding binding, List<ItemField> input,
    List<ItemField> output, List<DeclaredError> errors,
    List<SoapBinding.ElementName> details,
    List<ContractNotice> notices) implements ProposedCall {

  @Override
  public ServiceBinding.Transport transport(List<String> errorRefs) {
    List<SoapBinding.Fault> faults = new ArrayList<>();
    for (int index = 0; index < errorRefs.size(); index++) {
      faults.add(
          new SoapBinding.Fault(errorRefs.get(index), details.get(index)));
    }
    return new SoapBinding(binding.version(), binding.action(),
        binding.input(), binding.output(), faults).carrying(input, output);
  }
}
