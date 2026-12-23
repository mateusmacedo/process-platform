package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O resultado inteiro de um formulário: os ids dos campos que aparecem, os
 * valores mantidos, pela chave, e os rótulos dos cobrados e dos recusados.
 *
 * <p>
 * WHY: a conferência dos valores é interna do interpretador; o teste de cada
 * motor de expressões precisa do resultado dela para rodar os casos comuns, e
 * não só dos campos que aparecem.
 */
public record FormOutcome(List<String> visible, Map<String, Object> values,
    List<String> missing, List<String> invalid) {

  public static FormOutcome of(List<StepField> fields,
      Map<String, Object> values, ExpressionEngine expressions) {
    List<String> visible = FormVisibility.shown(fields, values, expressions)
        .stream().map(StepField::id).toList();
    RunFieldValues.Check check = RunFieldValues.check(fields, values,
        expressions);
    return new FormOutcome(visible, check.data(), check.missing(),
        check.invalid());
  }
}
