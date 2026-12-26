package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;

/**
 * Os objetos e as listas que a operação de uma etapa devolve, conferidos contra
 * a mensagem de saída dela e somados à conferência dos campos simples.
 */
final class StructuredResults {

  private StructuredResults() {
  }

  /**
   * Confere o resultado da etapa. O valor que não serve por inteiro é recusado
   * pelo caminho do que não serve ({@code itens[0].preco}).
   *
   * <p>
   * NOTE: a falta de um obrigatório só recusa a resposta da atividade: quem
   * resolve a etapa à mão não tem onde preencher um objeto ou uma lista.
   */
  static void check(RunFieldValues.Check check, RunStep step,
      Map<String, Object> values, RunEffect.ResolvedBy by) {
    for (ItemField field : step.structuredResults()) {
      if (by == RunEffect.ResolvedBy.ACTIVITY
          || values.get(field.name()) != null) {
        check(check, field, values.get(field.name()));
      }
    }
  }

  /** Confere o que a etapa já deixou, como a resposta da atividade. */
  static void checkKept(RunFieldValues.Check check, RunStep step,
      Map<String, Object> values) {
    check(check, step, values, RunEffect.ResolvedBy.ACTIVITY);
  }

  private static void check(RunFieldValues.Check check, ItemField field,
      Object value) {
    if (value == null) {
      if (field.required()) {
        check.missing().add(StructuredFields.labelOf(field));
      }
      return;
    }
    PayloadValues.Fitted fitted = PayloadValues.fitted(field, value);
    check.invalid().addAll(fitted.misfits());
    if (fitted.misfits().isEmpty()) {
      check.data().put(field.name(), fitted.value());
      check.entries().addAll(StructuredFields.entriesOf(field, value));
    }
  }
}
