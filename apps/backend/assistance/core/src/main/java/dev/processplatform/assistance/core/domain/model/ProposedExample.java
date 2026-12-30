package dev.processplatform.assistance.core.domain.model;

import java.util.List;

/**
 * Um caso para a pessoa conferir a regra: com estes valores, o ramo que se
 * espera seguir ou se o campo aparece.
 */
public record ProposedExample(List<ExampleValue> values,
    String expectedBranchId, boolean expectedVisible) {

  public ProposedExample {
    values = List.copyOf(values);
  }
}
