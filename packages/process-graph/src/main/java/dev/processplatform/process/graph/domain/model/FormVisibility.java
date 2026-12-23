package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * Os campos de um formulário que aparecem com as respostas dadas, pela regra
 * de cada um ({@link StepField#visibleWhen()}, ADR 0019).
 *
 * <p>
 * NOTE: uma passada na ordem da lista basta, porque a regra só enxerga as
 * respostas dos campos anteriores que aparecem. O campo aparece só quando a
 * regra resulta em verdadeiro: resposta que falta, resultado de outro tipo e
 * erro de escrita ou de cálculo o ocultam.
 *
 * <p>
 * WHY: é pública porque o serviço de tarefas também tira os campos ocultos ao
 * receber a decisão; com outra leitura dos valores, ele e a execução
 * discordariam sobre o mesmo formulário.
 */
public final class FormVisibility {

  private FormVisibility() {
  }

  /** Os campos que aparecem, na ordem; {@code values} vem pelo id do campo. */
  public static List<StepField> shown(List<StepField> fields,
      Map<String, Object> values, ExpressionEngine expressions) {
    Objects.requireNonNull(expressions, "expressions");
    Map<String, Object> answers = new LinkedHashMap<>();
    List<StepField> shown = new ArrayList<>();
    for (StepField field : fields) {
      if (isShown(field, answers, expressions)) {
        shown.add(field);
        RunFieldValues.answerOf(field, values).ifPresent(
            answer -> answers.put(RunFieldValues.keyOf(field), answer));
      }
    }
    return List.copyOf(shown);
  }

  private static boolean isShown(StepField field, Map<String, Object> answers,
      ExpressionEngine expressions) {
    if (!field.hasVisibilityRule()) {
      return true;
    }
    RunExpressions.Computed result = RunExpressions.rule(expressions,
        Names.trim(field.visibleWhen()), Scope.ofForm(answers));
    return Boolean.TRUE.equals(result.value());
  }
}
