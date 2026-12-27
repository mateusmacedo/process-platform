package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ServiceBinding;

/** A chamada HTTP com as estruturas convertidas. */
record HttpCall(ServiceOperation operation,
    OperationConversion.Converted converted) implements ProposedCall {

  @Override
  public List<ItemField> input() {
    return converted.input();
  }

  @Override
  public List<ItemField> output() {
    return converted.output();
  }

  @Override
  public List<ContractNotice> notices() {
    return converted.notices();
  }

  @Override
  public List<DeclaredError> errors() {
    return converted.failures().stream().map(this::errorOf).toList();
  }

  private DeclaredError errorOf(
      OperationConversion.ConvertedFailure failure) {
    String status = Integer.toString(failure.status());
    return new DeclaredError(status,
        ContractNames.errorCode(operation.name(), status),
        ContractNames.firstFilled(status, failure.description()),
        failure.fields());
  }

  @Override
  public ServiceBinding.Transport transport(List<String> errorRefs) {
    List<HttpBinding.Fault> faults = new ArrayList<>();
    for (int index = 0; index < errorRefs.size(); index++) {
      faults.add(new HttpBinding.Fault(errorRefs.get(index),
          converted.failures().get(index).status()));
    }
    return new HttpBinding(operation.method(), operation.path(),
        contentType(), converted.places(), converted.answers(), faults);
  }

  private String contentType() {
    boolean hasBody = converted.places().stream()
        .anyMatch(place -> place.place() == HttpBinding.Place.BODY);
    return hasBody ? operation.request().contentType() : null;
  }
}
